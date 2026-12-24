"""Writes functions/growth_limits.json from a growth-by-day run of the simulator (tools/economy-sim/league-power.sh).

  python3 tools/ops/growth_limits.py OUT/power.csv [2027-03-02]     # the date: the day of the public release

One curve per simulated account: the highest growth score up to the end of each day, starting with 0 on day 0. The run must hold
the heaviest payer there can be: a real one above every measured account would be listed. Until this has run for the shipped
rules growth_guard.py judges nobody.
"""
import csv
import datetime
import json
import sys
from itertools import accumulate
from pathlib import Path

OUT = Path(__file__).resolve().parents[2] / "functions/growth_limits.json"


def curves(rows):
    accounts = {}
    for row in rows:
        accounts.setdefault((row["profile"], row["seed"]), {})[int(row["day"])] = int(row["power"])
    if not accounts or any(sorted(days) != list(range(1, max(days) + 1)) for days in accounts.values()):
        raise SystemExit("Every day from 1 on must be there for every account")
    return [[0, *accumulate((days[n] for n in sorted(days)), max)] for days in accounts.values()]


if __name__ == "__main__":
    with open(sys.argv[1], encoding="utf-8") as f:
        found = curves(csv.DictReader(f))
    old = json.loads(OUT.read_text(encoding="utf-8"))
    opened = datetime.date.fromisoformat(sys.argv[2]).isoformat() if len(sys.argv) > 2 else old["opened"]
    text = json.dumps({"note": old["note"], "measured": datetime.date.today().isoformat(), "opened": opened, "curves": []}, indent=2)
    OUT.write_text(text.replace("[]", "[\n    " + ",\n    ".join(map(json.dumps, found)) + "\n  ]") + "\n", encoding="utf-8")
    print(f"{len(found)} accounts, {max(map(len, found)) - 1} days, highest {max(c[-1] for c in found)}")
