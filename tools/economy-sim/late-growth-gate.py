#!/usr/bin/env python3
"""Check the late-growth gate on launch-v1 results: late-growth-gate.py RESULT_DIR... [--csv ACCOUNTS.csv]"""
import csv
import sys
from statistics import median

ORDER = ["Free", "Ads", "Pass", "Spend30", "Spend100"]
DAYS = [14, 28, 56, 84]
JUMP_LIMIT, FREE_RUNS = 5.0, 3
STALL_LIMIT, STALL_FROM = 14.0, 21.0

args = sys.argv[1:]
target = None
if "--csv" in args:
    at = args.index("--csv")
    target = args[at + 1]
    del args[at:at + 2]
if not args:
    raise SystemExit(__doc__)


def rows(name):
    for folder in args:
        with open(f"{folder}/{name}", newline="") as source:
            yield from csv.DictReader(source)


accounts = {(r["profile"], int(r["seed"])): dict(profile=r["profile"], seed=int(r["seed"]), days=int(r["days"]),
            first_sync_day=r["sync_day"], lv124_day=r["lv124_day"], last_app_day=r["last_app_day"], runs=[], levels={}) for r in rows("seeds.csv")}
for r in rows("runs.csv"):
    accounts[r["profile"], int(r["seed"])]["runs"].append(r)
for r in rows("levels.csv"):
    accounts[r["profile"], int(r["seed"])]["levels"][int(r["level"])] = float(r["first_day"])

table = []
for key in sorted(accounts, key=lambda k: (ORDER.index(k[0]), k[1])):
    a = accounts[key]
    line = {k: a[k] for k in ("profile", "seed", "days")}
    line["resets"] = sum(r["ending"] == "reset" for r in a["runs"])
    line["syncs"] = sum(r["ending"] == "sync" for r in a["runs"])
    line["first_sync_day"] = f'{float(a["first_sync_day"]):.1f}' if a["first_sync_day"] else ""
    for day in DAYS:
        line[f"lv_day{day}"] = max(level for level, first in a["levels"].items() if first <= day) if day <= a["days"] else ""
    line["last_app_day"] = f'{float(a["last_app_day"]):.1f}' if a["last_app_day"] else ""
    # Every new best level after day 21 ends a wait. The wait still open on the last day counts too.
    times = sorted(a["levels"].values()) + [float(a["days"])]
    waits = [(b - a_, a_) for a_, b in zip(times, times[1:]) if b > STALL_FROM]
    wait, since = max(waits) if waits else (0.0, 0.0)
    line["longest_wait_days"], line["wait_from_day"] = f"{wait:.1f}", f"{since:.1f}"
    late = [(float(r["jump_digits"]), r) for r in a["runs"] if int(r["run"]) > FREE_RUNS]
    jump, at = max(late, key=lambda x: x[0]) if late else (0.0, None)
    line["largest_jump_digits"] = f"{jump:.2f}"
    line["jump_run"], line["jump_day"] = (at["run"], at["end_day"]) if at else ("", "")
    line["best_p_log10"] = f'{max(float(r["p_log10"]) for r in a["runs"]):.1f}'
    line["pass"] = "yes" if jump <= JUMP_LIMIT and wait <= STALL_LIMIT else "no"
    table.append(line)

if target:
    with open(target, "w", newline="") as out:
        writer = csv.DictWriter(out, table[0].keys(), lineterminator="\n")
        writer.writeheader()
        writer.writerows(table)
print(" ".join(table[0]))
for line in table:
    print(" ".join(str(v) if v != "" else "-" for v in line.values()))
print("\nmedians: profile accounts " + " ".join(f"lv{d}" for d in DAYS) + " last_app(reached) wait jump")
previous = None
for name in ORDER:
    group = [line for line in table if line["profile"] == name]
    if not group:
        continue
    levels = [median(line[f"lv_day{d}"] for line in group) if group[0][f"lv_day{d}"] != "" else None for d in DAYS]
    apps = [float(line["last_app_day"]) if line["last_app_day"] else float("inf") for line in group]
    order = "" if previous is None or all(x is None or x >= y for x, y in zip(levels, previous)) else "  ORDER BROKEN"
    print(name, len(group), *levels, f'{median(apps):.1f}({sum(x < float("inf") for x in apps)}/{len(group)})',
          max(float(line["longest_wait_days"]) for line in group), max(float(line["largest_jump_digits"]) for line in group), order)
    previous = levels
