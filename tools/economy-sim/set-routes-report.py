"""Check matched budgets, no-spend fallbacks and settled effects in set-routes output."""
import csv
import sys
from collections import Counter
from statistics import median

with open(sys.argv[1], encoding="utf8") as f:
    rows = list(csv.DictReader(f))
modes = ["hold", "old", "low", "arena", "mail", "both", "three"]
counters = ["counter100","counter200","counter400"]
modes += counters
players = [f"{p}-{i}" for p in ("Free", "Ads", "Pass", "Spend30", "Spend100") for i in range(1,9)]
days = ["2", "14", "35", "70"]
index = {(r["player"], r["day"], r["mode"]): r for r in rows}
assert len(index) == len(rows) == len(players)*len(days)*len(modes)
for player in players:
    for day in days:
        base = index[player, day, "hold"]
        for mode in modes:
            r = index[player, day, mode]
            for field in ["data", "units"]:
                assert r[field] == base[field] and 0 <= int(r["paid_"+field]) <= int(r[field])
            if r["result"] != "equipped":
                assert all(r[f] == base[f] for f in ("deck", "earned", "swipes", "fever_swipes"))
                assert all(int(r[f]) == 0 for f in ("paid_data", "paid_units", "paid_p"))
            for effect, allowed in [("guard_bp", ["old","low","both","three"]),
                                    ("ignition_bp", ["arena","both","three"]), ("cascades", ["mail","three"])]:
                if (mode not in allowed and (mode not in counters or effect=="cascades")) or r["result"] != "equipped":
                    assert not int(r[effect])

def compare(group, key, ref):
    delta = [int(r[key])-int(ref(r)) for r in group]
    return tuple(sum((x>0)-(x<0)==direction for x in delta) for direction in (1,0,-1))

print("mode, by day, blockers, median [data,tickets,defense bp,ignition bp], P vs hold, P vs muted, fever moves vs muted (+/=/-)")
for mode in modes[1:]:
    sample = [r for r in rows if r["mode"]==mode]
    group = [r for r in sample if r["result"]=="equipped"]
    print(mode, [sum(r["day"]==day for r in group) for day in days],
          dict(Counter(r["result"] for r in sample)),
          [median(int(r[f]) for r in group) if group else None for f in ("paid_data","paid_units","guard_bp","ignition_bp")],
          compare(group,"earned",lambda r:index[r["player"],r["day"],"hold"]["earned"]),
          compare(group,"earned",lambda r:r["muted_p"]),compare(group,"fever_swipes",lambda r:r["muted_fever"]))

for mode in counters:
    sample = [r for r in rows if r["mode"]==mode and r["result"]=="equipped"]
    def base(r):
        return index[r["player"],r["day"],"both"]
    assert all(all(r[k]==base(r)[k] for k in ["deck","paid_units","paid_data","paid_p"]) for r in sample)
    print(mode, "triggered",sum(int(r["counters"])>0 for r in sample),
          "median count/bp",median(int(r["counters"]) for r in sample),median(int(r["counter_bp"]) for r in sample),
          "P/fever/swipes vs both",*[compare(sample,k,lambda r:base(r)[k]) for k in ["earned","fever_swipes","swipes"]])
