"""Check closed-test GoogleSQL locally with an export-shaped synthetic Firebase input."""

import csv
import math
from pathlib import Path

import duckdb
import sqlglot


ROOT = Path(__file__).resolve().parents[2]
BALANCE = ROOT / "docs/balance"
FIXTURE = BALANCE / "closed-test-query-data"
NUMBERS = ("samples", "installs", "eligible_installs", "value", "p90")
STRINGS = {
    "ct_cohort": "cohort", "mode": "mode", "session_id": "sid", "source": "level_source",
    "result": "tap_result", "profile": "profile", "traffic_type": "traffic_type",
}
INTEGERS = {
    "input_ready_elapsed_ms": "ready_ms", "offer_id": "offer_id", "gap_id": "gap_id",
    "gap_ms": "gap_ms", "reward_only_ms": "reward_only_ms", "sync_no": "sync_no",
    "interval_ms": "interval_ms", "debug_mode": "debug_mode",
}


def export_view(db):
    def parameter(key, text, number):
        return f"struct_pack(key := '{key}', value := struct_pack(string_value := {text}, int_value := {number}))"

    params = [parameter(key, f"CAST({field} AS VARCHAR)", "NULL") for key, field in STRINGS.items()]
    params += [parameter(key, "NULL", f"CAST({field} AS BIGINT)") for key, field in INTEGERS.items()]
    db.read_csv(str(FIXTURE / "events.csv")).create_view("fixture")
    db.execute(f"""CREATE VIEW firebase_fixture AS
        SELECT player AS user_pseudo_id, name AS event_name, ts AS event_timestamp,
          [{", ".join(params)}] AS event_params, strftime(to_timestamp(ts / 1000000.0), '%Y%m%d') AS _TABLE_SUFFIX,
          struct_pack(id := 'io.github.graviton94.donotdisturb') AS app_info, 'ANDROID' AS platform
        FROM fixture""")


def local_sql():
    source = (BALANCE / "closed-test-queries.sql").read_text()
    sql = sqlglot.parse_one(source, read="bigquery").sql(dialect="duckdb", pretty=True)
    # A BigQuery UNNEST range variable names the element; DuckDB gives the table and its column names separately.
    return (sql.replace('"PROJECT_ID"."analytics_123456789"."events_*"', "firebase_fixture")
            .replace("FROM UNNEST(event_params) AS x", "FROM UNNEST(event_params) AS p(x)")
            .replace("FROM UNNEST(event_params)\n",
                     "FROM (SELECT param.key AS key, param.value AS value FROM UNNEST(event_params) AS fixture_params(param))\n"))


def verify():
    with duckdb.connect() as db:
        export_view(db)
        output = db.execute(local_sql())
        columns = [column[0] for column in output.description]
        rows = [dict(zip(columns, row)) for row in output.fetchall()]

    with (FIXTURE / "expected.csv").open(newline="") as file:
        expected = list(csv.DictReader(file))
    assert len(rows) == len(expected), rows
    for actual, target in zip(rows, expected, strict=True):
        for key, want in target.items():
            got = actual[key]
            if key in NUMBERS and want:
                assert got is not None and math.isclose(got, float(want), abs_tol=1e-9), (key, actual, target)
            else:
                assert got == (want or None), (key, actual, target)
    print(f"{len(rows)} expected KPI rows matched")


if __name__ == "__main__":
    verify()
