"""Smoke-test BigQuery query logic on synthetic GA4 events via SQLGlot and DuckDB.

Run from the repository root with sqlglot and duckdb installed. No cloud data is queried.
"""

import duckdb
from sqlglot import parse, exp
from pathlib import Path
from datetime import datetime, timezone, timedelta

db = duckdb.connect(":memory:")
db.execute("""CREATE TABLE fixture(
  _TABLE_SUFFIX VARCHAR, user_pseudo_id VARCHAR, event_name VARCHAR, event_timestamp BIGINT, platform VARCHAR,
  app_info STRUCT(id VARCHAR),
  event_params STRUCT(key VARCHAR, value STRUCT(string_value VARCHAR, int_value BIGINT, float_value DOUBLE, double_value DOUBLE))[]
)""")
rows = []


def ev(player, day, name, seconds=0, **params):
    t = datetime.fromisoformat(day).replace(tzinfo=timezone.utc) + timedelta(
        seconds=seconds
    )
    values = [
        {
            "key": key,
            "value": {
                "string_value": v if type(v) == str else None,
                "int_value": v if type(v) == int else None,
                "float_value": None,
                "double_value": v if type(v) == float else None,
            },
        }
        for key, v in params.items()
    ]
    rows.append(
        (
            t.strftime("%Y%m%d"),
            player,
            name,
            int(t.timestamp() * 1e6),
            "ANDROID",
            {"id": "io.github.graviton94.donotdisturb"},
            values,
        )
    )


for i in range(3):
    player = f"user-{i}"
    ev(player, "2026-12-01", "first_open")
    ev(player, "2026-12-01", "game_session_start", 30, session_id="a")
    ev(player, "2026-12-01", "ftue_step", 31, step=1)
    ev(player, "2026-12-01", "ftue_step", 32, step=4)
    ev(
        player,
        "2026-12-01",
        "ftue_exit",
        180,
        outcome="completed" if i < 2 else "skipped",
    )
    ev(
        player,
        "2026-12-01",
        "app_first_buy",
        110,
        session_id="a",
        foreground_elapsed_ms=80000,
        mode="normal",
        tier=1,
    )
    ev(
        player,
        "2026-12-01",
        "session_summary",
        600,
        session_id="a",
        foreground_ms=550000,
        active_ms=520000,
        profile="free",
    )
    ev(player, "2026-12-02", "game_session_start", 0, session_id="b")
    ev(
        player,
        "2026-12-02",
        "level_up",
        80,
        session_id="b",
        foreground_elapsed_ms=80000,
        mode="normal",
        highest=4,
    )
    ev(
        player,
        "2026-12-02",
        "session_summary",
        6300,
        session_id="b",
        foreground_ms=3800000,
        active_ms=3400000,
        profile="free",
    )
    ev(
        player,
        "2026-12-02",
        "chain",
        10,
        physical=3 if i == 0 else 0,
        actor="player",
        mode="normal",
        profile="free",
        sample_rate=0.05,
    )
    if i == 0:
        ev(player, "2026-12-02", "ad_impression", 11, attempt_id="one")
        ev(player, "2026-12-02", "ad_impression", 11, attempt_id="one")
        ev(player, "2026-12-02", "ad_grant", 12, attempt_id="one", outcome="granted")
        ev(
            player,
            "2026-12-02",
            "purchase_granted",
            13,
            first=1,
            renewal=0,
            outcome="granted",
        )
ev("risk", "2026-10-27", "first_open")
ev("risk", "2026-10-27", "game_session_start", 10)
ev("risk", "2026-10-27", "session_summary", 60, profile="free")
ev("risk", "2026-11-15", "content_unlock", 60, id="card-a", mode="normal")
ev("risk", "2026-11-26", "app_first_buy", 60, tier=6, mode="normal")
ev("risk", "2026-12-01", "level_up", 10, highest=76, mode="normal")
# Stable old-veteran samples exercise alarms and suppress retied duplicate events.
for i in range(301):
    player = f"veteran-{i}"
    ev(player, "2026-12-08", "achievement_rank", id="Chain10", metric_id="rank-8", rank=1, age_days=90)
    ev(player, "2026-12-08", "growth_snapshot", metric_id="growth-8", profile="free", max_app_rank=24, age_days=90)
    ev(player, "2026-12-08", "prestige_paid", id="sync", metric_id="sync-8", interval_active_ms=75 * 60_000)
    ev(player, "2026-12-08", "prestige_paid", 3, id="sync", metric_id="sync-8", interval_active_ms=75 * 60_000)
    ev(player, "2026-12-08", "income_reward", id="weekly", metric_id="reward-8",
       quoted_milliminutes=15_000, actual_milliminutes=6_000)
ev("debug-veteran", "2026-12-08", "achievement_rank", id="Chain10", metric_id="debug", rank=1, age_days=90, debug_mode=1)
db.executemany("INSERT INTO fixture VALUES (?,?,?,?,?,?,?)", rows)


def run(name):
    q = parse(Path("docs/balance/kpi-sql", name + ".sql").read_text(), read="bigquery")[
        -1
    ]
    vals = {
        "scan_start": "2026-10-15",
        "data_through": "2026-12-14",
        "launch_day": "2026-12-01",
    }

    def fix(n):
        if isinstance(n, exp.Table) and n.name == "events_*":
            return exp.to_table("fixture")
        if isinstance(n, exp.Column) and not n.table and n.name in vals:
            return exp.cast(exp.Literal.string(vals[n.name]), "DATE")
        return n

    q = q.transform(fix)
    cur = db.execute(q.sql("duckdb"))
    return [dict(zip([c[0] for c in cur.description], row)) for row in cur.fetchall()]


for p in sorted(Path("docs/balance/kpi-sql").glob("*.sql")):
    result = run(p.stem)
    assert result, p
    if p.stem == "opening-gaps":
        assert (
            len(result) == 3
            and result[0]["coverage_installs"] == 3
            and result[0]["p90_seconds"] == 520
        )
    if p.stem == "physical-chains":
        assert abs(result[0]["physical3_rate"] - 1 / 3) < 1e-6
    if p.stem == "rewarded-ads":
        assert any(r["impressions"] == 1 and r["grants"] == 1 for r in result)
    if p.stem == "first-purchase":
        assert result[0]["purchasers"] == 1
    if p.stem == "progression-risk":
        assert result[0]["bought_t6"] == 1
    if p.stem == "ftue-funnel":
        assert next(r["reached"] for r in result if r["stage"] == "completed") == 2
    if p.stem == "retention":
        assert next(r["returned"] for r in result if r["day_n"] == 1) == 3
    if p.stem == "sessions":
        assert any(r["installs"] == 3 and r["summarized"] == 3 for r in result)
    if p.stem == "achievement-ranks":
        assert result[0]["installs"] == 301 and result[0]["p50_rank"] == 1 and result[0]["alert"]
    if p.stem == "app-upgrade-stages":
        assert result[0]["p50_stage"] == 24 and result[0]["alert"]
    if p.stem == "prestige-intervals":
        assert result[0]["p90_active_minutes"] == 75 and result[0]["completed"] == 301 and result[0]["alert"]
    if p.stem == "income-reward-minutes":
        assert result[0]["p50_actual_minutes"] == 6 and result[0]["p50_quoted_minutes"] == 15 and result[0]["alert"]
    print(p.name, len(result), "ok")
