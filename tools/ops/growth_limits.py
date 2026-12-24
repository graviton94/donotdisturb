"""Writes functions/growth_limits.json from a growth-by-day run of the simulator (tools/economy-sim/league-power.sh).

  python3 tools/ops/growth_limits.py OUT/power.csv [2027-03-02]     # the date: the day of the public release

best[n] is the highest growth score any account had at the end of day n+1. The run must hold the heaviest payer, or honest
players who pay a lot would stand above the table. Until this has run for the shipped rules growth_guard.py judges nobody.
"""
import csv
import datetime
import json
import sys
from pathlib import Path

OUT = Path(__file__).resolve().parents[2] / "functions/growth_limits.json"


def best_by_day(rows):
    top, accounts = {}, set()
    for row in rows:
        day, power = int(row["day"]), int(row["power"])
        top[day] = max(top.get(day, 0), power)
        accounts.add((row["profile"], row["seed"]))
    if not top or sorted(top) != list(range(1, max(top) + 1)):
        raise SystemExit("Every day from 1 on must be in the file")
    best = []
    for day in sorted(top):
        best.append(max(top[day], best[-1] if best else 0))   # a reset lowers a score, never what an account could show
    return best, len(accounts)


if __name__ == "__main__":
    with open(sys.argv[1], encoding="utf-8") as f:
        best, accounts = best_by_day(csv.DictReader(f))
    old = json.loads(OUT.read_text(encoding="utf-8"))
    opened = datetime.date.fromisoformat(sys.argv[2]).isoformat() if len(sys.argv) > 2 else old["opened"]
    OUT.write_text(json.dumps({**old, "measured": datetime.date.today().isoformat(), "accounts": accounts, "opened": opened, "best": best}, indent=2) + "\n", encoding="utf-8")
    print(f"{accounts} accounts, {len(best)} days, best on the last day {best[-1]}")
