#!/usr/bin/env python3
"""Run the repository's GoogleSQL and emit an alerts-only Markdown report."""
import argparse
import datetime as dt
import json
import re
import subprocess
import sys
from pathlib import Path
from bigquery_rest import BigQuery, QueryError

SQL = Path(__file__).resolve().parents[2] / "docs" / "balance" / "kpi-sql"
DATASET = re.compile(r"[a-z][a-z0-9-]{4,28}[a-z0-9]\.analytics_\d+")
SAMPLE_KEYS = {"installs", "eligible", "samples", "participants", "completed", "count", "summarized"}


def alerts(row):
    return [key for key, value in row.items() if (key == "alert" or key.endswith("_alert"))
            and (value is True or isinstance(value, str) and value.lower() == "true")]


def inline(value):
    return str(value).replace("\n", " ").replace("`", "'")


def failure_reason(error):
    if isinstance(error, QueryError):
        return {
            "accessDenied": "BigQuery 작업 또는 테이블 권한 필요",
            "notFound": "데이터 세트 또는 일별 테이블 없음",
            "invalidQuery": "GoogleSQL 검사 오류",
            "quotaExceeded": "BigQuery 쿼리 한도 초과",
        }.get(error.reason, f"BigQuery HTTP {error.code}")
    # Only fixed labels are written. BigQuery diagnostics may include project or row details.
    if isinstance(error, subprocess.CalledProcessError):
        detail = ((error.stderr or "") + "\n" + (error.stdout or "")).lower()
        if "bigquery.jobs.create" in detail:
            return "프로젝트 BigQuery 작업 권한 필요"
        if any(word in detail for word in ("bigquery.tables.getdata", "access denied", "permission denied")):
            return "데이터 세트 또는 테이블 읽기 권한 필요"
        if "has not been used" in detail or "api is disabled" in detail:
            return "BigQuery API 비활성"
        if "bytes billed" in detail:
            return "쿼리 바이트 한도 초과"
        if "not found" in detail:
            return "데이터 세트 또는 일별 테이블 없음"
        if "unknown command line flag" in detail or "unrecognized flag" in detail:
            return "BigQuery 명령 옵션 오류"
        if "syntax error" in detail or "unrecognized name" in detail or "no matching signature" in detail:
            return "GoogleSQL 검사 오류"
    return type(error).__name__


def report(dataset, launch, location, bytes_limit, today, cli="bq", client=None):
    lines = [f"# 밸런스 경보 {today}", "", f"데이터 세트 `{dataset}`", ""]
    failures = 0
    warnings = 0
    for query in sorted(SQL.glob("*.sql")):
        statement = query.read_text(encoding="utf-8").replace("PROJECT_ID.analytics_123456789", dataset)
        command = [cli, f"--project_id={dataset.split('.')[0]}", f"--location={location}", "--quiet", "query",
                   "--use_legacy_sql=false", "--format=json", "--max_rows=1000",
                   f"--maximum_bytes_billed={bytes_limit}"]
        if "@launch_day" in statement:
            if launch is None:
                lines.append("- **대기** `opening-gaps` · 공개 출시 UTC 날짜가 설정되면 실행합니다.")
                continue
            command.append(f"--parameter=launch_day:DATE:{launch}")
        try:
            if client is None:
                result = subprocess.run(command, input=statement, text=True, capture_output=True, check=True, timeout=240)
                output = result.stdout.strip()
                rows = json.loads(output) if output else []
            else:
                rows = client.query(statement, launch if "@launch_day" in statement else None)
            if not isinstance(rows, list) or not all(isinstance(row, dict) for row in rows):
                raise ValueError("expected BigQuery JSON rows")
        except (OSError, subprocess.SubprocessError, ValueError, QueryError) as error:
            # Print no CLI error bodies, credentials or row data on a query failure.
            lines.append(f"- **실행 실패** `{query.stem}` ({failure_reason(error)})")
            failures += 1
            continue
        if not rows:
            lines.append(f"- **표본 없음** `{query.stem}`")
        for row in rows:
            matches = alerts(row)
            if not matches:
                continue
            warnings += len(matches)
            dimensions = ("utc_day", "day_n", "stage", "band", "phase", "profile", "kind", "source", "axis", "response")
            details = [f"{k}={inline(v)}" for k, v in row.items() if v is not None and
                       (k in dimensions or k in SAMPLE_KEYS or k.startswith(("p50", "p90", "threshold"))
                        or k.endswith(("_rate", "_share", "_seconds", "_days", "_limit")))]
            annotation = " · ".join(details)
            lines.append(f"- `{query.stem}` — {', '.join(matches)}" + (f" · {annotation}" if annotation else ""))
    if failures == 0 and warnings == 0:
        lines.append("실행된 쿼리에 임계값 초과 경보가 없습니다.")
    lines.extend(("", f"경보 {warnings}건 · 실행 실패 {failures}건", ""))
    return "\n".join(lines), failures


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("dataset", help="Google Cloud project and GA4 export dataset, e.g. project-id.analytics_123")
    parser.add_argument("--launch-day", type=dt.date.fromisoformat, help="Public launch in UTC (YYYY-MM-DD)")
    parser.add_argument("--location", default="US", help="BigQuery dataset location")
    parser.add_argument("--max-bytes", default=20_000_000_000, type=int, help="Bytes billed per query")
    parser.add_argument("--output", type=Path, help="Markdown path, stdout by default")
    parser.add_argument("--rest", action="store_true", help="Read structured results through the BigQuery REST API")
    parser.add_argument("--speed-grants", action="store_true", help="Include the aggregate speed subscription audit")
    args = parser.parse_args()
    if not DATASET.fullmatch(args.dataset) or args.max_bytes <= 0:
        parser.error("expected project.analytics_<number> and a positive byte limit")
    client = BigQuery(args.dataset.split(".")[0], args.location, args.max_bytes) if args.rest else None
    summary, failures = report(args.dataset, args.launch_day, args.location, args.max_bytes,
                               dt.datetime.now(dt.timezone.utc).date(), client=client)
    if args.speed_grants and client is not None:
        audit = (SQL.parent / "speed-grant-audit.sql").read_text(encoding="utf-8")
        try:
            rows = client.query(audit.replace("PROJECT_ID.analytics_123456789", args.dataset))
            summary += "\n## 배속 패스 지급 · 최근 14일 UTC\n"
            for product in ("Turbo", "Ultra"):
                row = next((r for r in rows if r.get("product") == product), {})
                note = f"{product} · 지급 {int(row.get('granted', 0))} · 거부 {int(row.get('refused', 0))}"
                summary += f"\n- {note}"
                print(f"::notice::{note}", file=sys.stderr)
        except (OSError, ValueError, QueryError) as error:
            summary += f"\n- **실행 실패** `speed-grants` ({failure_reason(error)})\n"
            failures += 1
    if args.output is not None:
        args.output.write_text(summary, encoding="utf-8")
    else:
        sys.stdout.write(summary)
    return 2 if failures else 0


if __name__ == "__main__":
    raise SystemExit(main())
