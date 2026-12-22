"""Verify matched growth windows, including the original pilot before settlement changes."""
import csv
from pathlib import Path
from statistics import median

data = Path(__file__).resolve().parents[2] / "docs/balance/decision-data"

def read(name):
    with (data / name).open() as f:
        out = {}
        for r in csv.DictReader(f):
            if r["profile"] == "Fixture":
                continue
            key = tuple(r.pop(k) for k in ("profile", "day", "id", "tier"))
            group = out.setdefault(r.pop("mode"), {})
            assert key not in group
            group[key] = {k: int(v) for k, v in r.items()}
        return out

base = read("build-identity.csv")["live"]
runs = read("card-relay.csv")
assert base.keys() == runs["live"].keys() == runs["clean"].keys()
assert runs["hold"].keys() == runs["drop"].keys() == runs["pilot"].keys() == {k for k in base if k[2] == "cascade"}
for k, r in base.items():
    assert all(r[f] == runs["live"][k][f] for f in r), k

fields = "moves triples follow held rescued otp lotto afterSupport drops".split()
for name, rows in runs.items():
    print(name, len(rows), dict(zip(fields, (sum(r[f] for r in rows.values()) for f in fields))))
    if name == "live":
        continue
    ref = runs["live" if name in ("clean","pilot") else "clean"]
    print("control moves/triples/follow", *(sum(ref[k][f] for k in rows) for f in ("moves","triples","follow")))
    for f in ["direct", "wallet", "level"]:
        pairs = [(rows[k][f], ref[k][f]) for k in rows]
        ratios = [a/b for a,b in pairs]
        print(f,"lower/same/higher",sum(a<b for a,b in pairs),sum(a==b for a,b in pairs),sum(a>b for a,b in pairs),
              ">=1% change",sum(abs(a-b)*100>=b for a,b in pairs),"ratio",min(ratios),median(ratios),max(ratios))
    if name == "hold":
        assert all(r["follow"] == ref[k]["follow"] + r["rescued"] for k,r in rows.items())
        print("windows held/rescued", *(sum(r[f]>0 for r in rows.values()) for f in ("held","rescued")))
    if name == "clean":
        for k,r in rows.items():
            if r["level"] != ref[k]["level"]:
                print(k, ref[k]["level"], r["level"])
