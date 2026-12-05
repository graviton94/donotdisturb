"""Check the deployment GoogleSQL against synthetic Firebase-shaped events."""
from datetime import datetime, timezone
from pathlib import Path

import duckdb
import sqlglot


SQL = Path(__file__).resolve().parents[2] / "docs/balance/kpi-sql/miru-opening.sql"
START = int(datetime(2026, 12, 7, tzinfo=timezone.utc).timestamp()) * 1_000_000
SECOND = 1_000_000
STRINGS = ("ct_cohort", "flow", "mode", "session_id", "step_id", "stage", "kind", "result", "traffic_type")
NUMBERS = ("foreground_elapsed_ms", "install_input_ms", "debug_mode")


def verify():
    with duckdb.connect() as db:
        db.execute("CREATE TABLE fixture (player VARCHAR, name VARCHAR, ts BIGINT, " +
                   ", ".join(f"{key} VARCHAR" for key in STRINGS) + ", " +
                   ", ".join(f"{key} BIGINT" for key in NUMBERS) + ")")

        def event(p, sec, name, **params):
            defaults = {"ct_cohort": "closed-01", "session_id": "one", "mode": "normal"}
            defaults.update(params)
            fields = [p, name, START + sec * SECOND, *(defaults.get(k) for k in (*STRINGS, *NUMBERS))]
            db.execute(f"INSERT INTO fixture VALUES ({','.join('?' for _ in fields)})", fields)

        def step(p, sec, value, **kw):
            event(p, sec, "ftue_step", flow="onboarding_v3", step_id=value, **kw)

        step("accept", 0, "greet", foreground_elapsed_ms=0)
        step("accept", 3, "world", foreground_elapsed_ms=3_000)
        step("accept", 4, "world", foreground_elapsed_ms=4_000)
        event("accept", 12, "first_swipe", foreground_elapsed_ms=9_000)
        step("accept", 15, "high_five", foreground_elapsed_ms=12_000)
        step("accept", 18, "notice_offer", foreground_elapsed_ms=15_000)
        event("accept", 19, "ct_miru_notice_choice", result="accept")
        event("accept", 20, "ct_miru_reminder", stage="permission", kind="energy", result="granted")
        step("accept", 21, "handoff")
        step("accept", 24, "wait")
        event("accept", 100, "ct_miru_reminder", stage="first_depleted", kind="energy")
        event("accept", 102, "ct_miru_battery_help", install_input_ms=54_000)
        event("accept", 103, "ct_miru_battery_help")
        event("accept", 120, "ct_miru_foreground")  # momentary visibility, not a return
        event("accept", 405, "ct_miru_reminder", stage="posted", kind="energy")
        event("accept", 505, "ct_miru_reminder", stage="opened", kind="energy")
        event("accept", 506, "ct_miru_foreground")
        event("accept", 507, "game_session_start", session_id="two")

        step("skip", 0, "greet", foreground_elapsed_ms=100)
        event("skip", 40, "first_swipe", foreground_elapsed_ms=35_100)
        step("skip", 50, "notice_offer")
        event("skip", 52, "ct_miru_notice_choice", result="skip")
        step("skip", 53, "wait")
        event("skip", 102, "ct_miru_reminder", stage="permission", kind="energy", result="denied")
        event("skip", 150, "ct_miru_reminder", stage="first_depleted", kind="energy")

        step("restored", 0, "greet", foreground_elapsed_ms=0)
        event("restored", 42, "first_swipe", foreground_elapsed_ms=10_000, session_id="two")
        step("restored", 46, "notice_offer")
        event("restored", 47, "ct_miru_notice_choice", result="accept")
        event("restored", 3000, "ct_miru_reminder", stage="permission", kind="energy", result="granted")

        step("unavailable", 0, "greet", foreground_elapsed_ms=0)
        step("unavailable", 24, "notice_offer")
        event("unavailable", 25, "ct_miru_notice_choice", result="accept")
        step("unavailable", 85, "notice_unavailable")
        step("unavailable", 90, "wait")

        step("debug", 0, "greet", debug_mode=1)
        step("other", 0, "greet", ct_cohort="closed-02")
        step("internal", 0, "greet", traffic_type="internal")

        def param(key, text, number):
            return f"struct_pack(key := '{key}', value := struct_pack(string_value := {text}, int_value := {number}))"

        params = [param(key, key, "NULL") for key in STRINGS]
        params.extend(param(key, "NULL", key) for key in NUMBERS)
        db.execute(f"""CREATE VIEW firebase_fixture AS
            SELECT player AS user_pseudo_id, name AS event_name, ts AS event_timestamp,
            [{", ".join(params)}] AS event_params,
            strftime(to_timestamp(ts / 1000000.0), '%Y%m%d') AS _TABLE_SUFFIX,
            struct_pack(id := 'io.github.graviton94.donotdisturb') AS app_info, 'ANDROID' AS platform
            FROM fixture""")
        source = SQL.read_text().replace("DATE_SUB(CURRENT_DATE(), INTERVAL 1 DAY)", "DATE '2026-12-31'")
        sql = sqlglot.parse_one(source, read="bigquery").sql(dialect="duckdb", pretty=True)
        sql = (sql.replace('"PROJECT_ID"."analytics_123456789"."events_*"', 'firebase_fixture')
               .replace("FROM UNNEST(event_params) AS x", "FROM UNNEST(event_params) AS p(x)")
               .replace("FROM UNNEST(event_params)\n",
                        "FROM (SELECT param.key AS key, param.value AS value FROM UNNEST(event_params) AS f(param))\n"))
        rows = {(metric, segment): (observed, eligible, value) for metric, segment, observed, eligible, value, _ in db.execute(sql).fetchall()}
        expected = {
            ("opening_reach", "greet"): (4, 4, 1.0),
            ("opening_step_foreground_p90", "greet"): (1, 4, 3.0),
            ("opening_reach", "world"): (1, 4, 0.25),
            ("opening_reach", "high_five"): (1, 4, 0.25),
            ("opening_step_foreground_p90", "high_five"): (1, 1, 3.0),
            ("first_swipe_foreground_p90", "same_session"): (2, 4, 35.0),
            ("permission", "accept"): (3, 4, 0.75),
            ("permission", "skip"): (1, 4, 0.25),
            ("permission", "granted"): (1, 4, 0.25),
            ("permission", "denied"): (0, 4, 0.0),
            ("permission", "unavailable"): (1, 4, 0.25),
            ("permission", "accept_unresolved"): (1, 4, 0.25),
            ("first_battery_help", "all"): (1, 2, 0.5),
            ("first_battery_help", "first_input_600s"): (1, 1, 1.0),
            ("battery_help_return_24h", "all"): (1, 1, 1.0),
            ("choice_to_play_p90", "granted"): (1, 1, 5.0),
            ("choice_to_play_p90", "skip"): (1, 1, 1.0),
            ("choice_to_play_p90", "unavailable"): (1, 1, 65.0),
            ("choice_to_play_p90", "accept_unresolved"): (0, 1, None),
            ("reminder_posted", "energy"): (1, 1, None),
            ("reminder_opened", "energy"): (1, 1, None),
        }
        for key, values in expected.items():
            assert rows[key] == values, (key, rows[key], values)
        print(f"{len(expected)} Miru opening metrics matched")


if __name__ == "__main__":
    verify()
