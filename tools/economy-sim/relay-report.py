"""Compare paired windows, charging each purchased rank once."""
import csv
from statistics import median
import sys

with open(sys.argv[1],encoding="utf-8") as f:
    rows=list(csv.DictReader(f))
base={(r["player"],r["day"]):r for r in rows if r["mode"]=="hold"}
assert len(base)==160 and len(rows)==1760
print("route / equipped at snapshots / hits / median data, tickets, activations / P vs hold (+ = -) / vs muted (+ = -) / median gain % vs muted")
for mode in dict.fromkeys(r["mode"] for r in rows):
    subset=[r for r in rows if r["mode"]==mode]
    assert len(subset)==160 and {(r["player"],r["day"]) for r in subset}==set(base)
    group=[]
    for r in subset:
        b=base[r["player"],r["day"]]
        for k in ("units","data"):
            assert r[k]==b[k] and 0<=int(r["paid_"+k])<=int(b[k])
        if r["result"]!="equipped":
            assert all(b[k]==r[k] for k in ("earned","swipes","deck","paid_p","paid_data","paid_units"))
            continue
        r["hold"]=b["earned"]
        group.append(r)
    if not group:
        continue
    def split(ref):
        delta=[int(r["earned"])-int(r[ref]) for r in group]
        return [sum((v>0)-(v<0)==i for v in delta) for i in [1,0,-1]]
    print(mode,[sum(r["day"]==d for r in group) for d in ("2","14","35","70")],
          sum(int(r["link_hits"])>0 for r in group),
          [median(int(r[k]) for r in group) for k in ["paid_data","paid_units","link_hits"]],
          split("hold"),split("muted_p"),
          round(median((int(r["earned"])/int(r["muted_p"])-1)*100 for r in group if int(r["muted_p"])),2))
