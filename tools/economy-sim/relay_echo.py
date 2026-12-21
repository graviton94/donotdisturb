"""Check the paired replay and report realized follow-ups, not just suggested moves."""
import csv
import sys
from collections import defaultdict
from pathlib import Path

root = Path(__file__).resolve().parents[2] / "docs/balance/relay-forecast-data"


def key(r):
    return r["profile"], r["day"], r["deck"]


with open(root/"return-spend.csv") as f:
    prior = {key(r): r for r in csv.DictReader(f) if r["mode"] == "plan"}
groups = defaultdict(dict)
with open(sys.argv[1]) as f:
    for r in csv.DictReader(f):
        g = groups[key(r)]
        assert r["mode"] not in g
        g[r["mode"]] = {k:int(v) for k,v in r.items() if k not in ("profile","day","deck","mode")}
assert len(groups) == 80 and groups.keys() == prior.keys()
modes = ("base","same","wait","any","pair","anyWait")
for k,g in groups.items():
    assert set(g)==set(modes)
    for field in ("opening","moves","wins","direct","power","wallet"):
        old = int(prior[k]["successes" if field=="wins" else field])
        assert g["base"][field]==old, (k,field,old,g["base"][field])
    for r in g.values():
        assert r["opening"]==g["base"]["opening"]
        assert 0<=r["followed"]<=r["replaced"]<=r["eligible"]<=r["wins"]
        if not r["replaced"]:
            assert r==g["base"]
for deck in ("all","original","small"):
    cases = [g for k,g in groups.items() if deck=="all" or k[-1]==deck]
    for m in modes:
        batch = [g[m] for g in cases]
        def total(name):
            return sum(r[name] for r in batch)
        def delta(name):
            return [sum((g[m][name]-g["base"][name])*sign>0 for g in cases) for sign in (1,-1)]
        print(deck,m, *(total(k) for k in ("moves","wins","eligible","replaced","followed","triples","blank","bursts")),
              "sessions",sum(r["replaced"]>0 for r in batch),"triples%", round(total("triples")*100/total("moves"),3),
              "triple W/L",delta("triples"),"direct W/L",delta("direct"))
