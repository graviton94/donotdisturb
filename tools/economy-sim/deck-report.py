"""Check matched decks and report 15-minute changes by target and tier."""
import csv
import statistics
import sys
from collections import defaultdict

groups = defaultdict(dict)
with open(sys.argv[1], encoding="utf-8") as f:
    for row in csv.DictReader(f):
        key = tuple(row[k] for k in ("set", "tier", "player", "day"))
        assert row["deck"] not in groups[key]
        groups[key][row["deck"]] = row
for g in groups.values():
    assert set(g) == {"first", "choice", "current", "muted", "sustain"}
    assert g["choice"]["apps"] == g["muted"]["apps"]
    assert g["choice"]["base"] == g["muted"]["base"]
    assert int(g["choice"]["base"]) >= int(g["first"]["base"])
print("set tier n ready control P_wins ties losses median_pct fever_moves_delta bursts_delta")
for target in sorted({k[:2] for k in groups} | {("all", "-")}):
    rows = [g for k, g in groups.items() if target[0]=="all" or k[:2]==target]
    for base in ("current","first","muted"):
        def delta(field):
            return sum(int(g["choice"][field])-int(g[base][field]) for g in rows)
        paid = [(int(g["choice"]["paid"])-int(g[base]["paid"]))*100/int(g[base]["paid"]) for g in rows]
        print(*target,len(rows),sum(g["choice"]["rank_ready"]=="true" for g in rows),base,
              sum(d>0 for d in paid),paid.count(0),sum(d<0 for d in paid),
              round(statistics.median(paid),3),delta("fever"),delta("bursts"))
alt = [g for g in groups.values() if g["choice"]["apps"] != g["sustain"]["apps"]]
print("alternative pairs",len(alt))
for field in ("swipes","bursts","fever","paid","base"):
    ds = [int(g["sustain"][field])-int(g["choice"][field]) for g in alt]
    print(field,sum(d>0 for d in ds),ds.count(0),sum(d<0 for d in ds),
          sum(ds) if field not in ("paid","base") else "n/a")
