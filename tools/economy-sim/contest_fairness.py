"""Points won by swiping, by deck size and growth: the table behind the record board. Input: contest-fairness CSV.

    economy-sim contest-fairness DIRECTORY/builds.tsv OUT.csv 24 1,3,28,84 3,4,5,6,8,10   # weeks per theme, days, deck sizes
    python3 tools/economy-sim/contest_fairness.py OUT.csv

DIRECTORY is the output of league-power.sh, so the growth comes from real accounts.
A cell is the mean of every account and week in it, * marks a deck the game would not let that account play. The last
lines show how far the accounts stand apart as they really play and if every board held the same number of kinds.
"""
import csv
import sys
from collections import defaultdict
from statistics import mean, pstdev

with open(sys.argv[1], encoding="utf-8") as f:
    rows = [dict(r, day=int(r["day"]), gained=int(r["gained"])) for r in csv.DictReader(f)]
days = sorted({r["day"] for r in rows})
sizes = ["own"] + sorted({r["size"] for r in rows} - {"own"}, key=int)

for theme in ("plan", "spam", "fever"):
    here = [r for r in rows if r["theme"] == theme]
    weeks = len({r["week"] for r in here})
    print(f"\n## {theme}: {weeks} weeks, {len({(r['profile'], r['seed']) for r in here})} accounts")
    print("day".ljust(5) + "apps".rjust(6) + "".join(s.rjust(8) for s in sizes) + "   spread of one account's weeks")
    table = defaultdict(list)
    for r in here:
        table[r["day"], r["size"]].append(r)
    for day in days:
        own = table[day, "own"]
        cells = [f"{mean(r['gained'] for r in table[day, s]):.0f}" + ("" if all(r["legal"] == "true" for r in table[day, s]) else "*") for s in sizes]
        by_account = defaultdict(list)
        for r in own:
            by_account[r["profile"], r["seed"]].append(r["gained"])
        print(str(day).ljust(5) + f"{mean(int(r['apps']) for r in own):.1f}".rjust(6) + "".join(c.rjust(8) for c in cells)
              + f"   ±{mean(pstdev(x) for x in by_account.values()):.0f}")
    parts = ("burst", theme, "forecast") if theme == "plan" else ("burst", theme)
    print("own deck, by source: " + "; ".join(f"day {day} " + " ".join(f"{p} {mean(int(r[p]) for r in table[day, 'own']):.0f}" for p in parts) for day in days))

print("\n## Highest against lowest day (mean gained)")
print("theme".ljust(7) + "".join(s.rjust(8) for s in sizes))
for theme in ("plan", "spam", "fever"):
    cells = []
    for s in sizes:
        means = [mean(r["gained"] for r in rows if (r["theme"], r["size"], r["day"]) == (theme, s, day)) for day in days]
        cells.append(f"x{max(means) / min(means):.2f}")
    print(theme.ljust(7) + "".join(c.rjust(8) for c in cells))
