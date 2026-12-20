"""Compare branches within each saved session. No cross-day summing of alternative purchases."""
import csv, sys
from pathlib import Path
from statistics import median
from collections import Counter, defaultdict
from itertools import product

if not __debug__:
    raise RuntimeError("Assertions required")
replay, source, out = map(Path, sys.argv[1:])
out.mkdir(parents=True,exist_ok=True)
def read(p):
    with p.open(encoding="utf8") as f:
        return list(csv.DictReader(f))
def save(name, rows):
    with (out/(name+".csv")).open("w",encoding="utf8",newline="") as f:
        w=csv.DictWriter(f,fieldnames=list(rows[0]),lineterminator="\n")
        w.writeheader()
        w.writerows(rows)

anchor=read(Path(__file__).resolve().parents[2]/"docs/balance/release-data/mastery.csv")
profiles=list(dict.fromkeys(x["profile"] for x in anchor))
assert len(profiles)==5
for p in profiles:
    assert read(replay/(p+"-1-168.csv"))==[x for x in anchor if x["profile"]==p],p
raw=read(source)
groups=defaultdict(dict)
for r in raw:
    key=(r["profile"],int(r["day"]))
    assert key[0] in profiles and 113<=key[1]<=168 and r["seed"]=="1"
    action=(r["set"],int(r["tier"]),r["mode"])
    assert action not in groups[key]
    groups[key][action]=r
    if r["result"]=="equipped":
        assert int(r["shortfall"])==0 and int(r["wallet"])>=int(r["cost_data"]) and int(r["vouchers"])>=int(r["cost_units"])
        assert int(r["base_p"])>0 and int(r["paid"])>=0 and int(r["muted_p"])>=0
        assert 0<=int(r["hits"])<=int(r["swipes"])
        if r["mode"]=="preserve": assert r["relay"]=="2" and r["mutation_lost"]=="false"
    else: assert not r["paid"]
sets=["cascade","ignition","firewall"]
for window in groups.values():
    assert set(window)==set(product(sets,[1,2],["replace","preserve"]))
    for k in ("wallet","vouchers","base_p","original","base_swipes"):
        assert len({r[k] for r in window.values()})==1
    for name,n in product(sets,[1,2]):
        a,b=window[name,n,"replace"],window[name,n,"preserve"]
        for k in ("cost_p","cost_data","cost_units","shortfall"): assert a[k]==b[k]
        if a["deck"]==b["deck"]: assert a["paid"]==b["paid"]
assert set(k[0] for k in groups)==set(profiles)
costs=read(out/"collection.csv")
assert len(costs)==10 and {(r["profile"],r["goal"]) for r in costs}==set(product(profiles,["top","all5"]))
for r in costs:
    assert r["day"]=="168" and r["apps"]=="11" and r["seed"]=="1"
    assert 0<=int(r["use_units"])<=int(r["units"])
    assert 0<=int(r["use_data"])<=int(r["data_only"])
    assert int(r["surplus"])==int(r["data"])-int(r["use_data"])
    assert r["data"]==next(iter(groups[r["profile"],168].values()))["wallet"]
components=read(out/"sources.csv")
assert len(components)==len(groups)
assert {(r["profile"],int(r["day"])) for r in components}==set(groups)
for r in components:
    for sample in groups[r["profile"],int(r["day"])].values():
        assert r["total"]==sample["base_p"]
        assert int(sample["base_direct"])==int(r["earned"])-int(r["floor_in_earned"])>0
for r in raw:
    assert int(r["reinvest_cost"])<=int(r["budget_p"])
    if r["rebuilt_p"]:
        assert int(r["extra_p"])+int(r["cost_p"])<=int(r["budget_p"])
def med(series):
    x=list(series)
    return round(median(x),4) if x else ""
def summary(p,name,n,mode):
    rows=[r for r in raw if (p=="all" or r["profile"]==p) and (name=="all" or (r["set"]==name and int(r["tier"])==n)) and r["mode"]==mode]
    ok=[r for r in rows if r["result"]=="equipped"]
    built=[r for r in ok if r["rebuilt_p"]]
    count=Counter(r["result"] for r in rows)
    return dict(profile=p,route=name,tier=n,mode=mode,samples=len(rows),equipped=len(ok),
        no_app=count["Acquire"],level=count["PlayerLevel"],rank=count["AppRank"],budget=count["budget"],slots=count["slots"],
        data=med(int(r["cost_data"]) for r in ok),units=med(int(r["cost_units"]) for r in ok),
        dropped_relay=sum(r["relay"]!="2" for r in ok),lost_mutation=sum(r["mutation_lost"]=="true" for r in ok),
        wins=sum(int(r["paid"])>int(r["base_p"]) for r in ok),
        ties=sum(r["paid"]==r["base_p"] for r in ok),
        delta_pct=med((int(r["paid"])/int(r["base_p"])-1)*100 for r in ok),
        net_wins=sum(int(r["paid"])-int(r["cost_p"])>int(r["base_p"]) for r in ok),
        meaningful_wins=sum(int(r["paid"])*100>=int(r["base_p"])*105 for r in ok),
        meaningful_losses=sum(int(r["paid"])*100<=int(r["base_p"])*95 for r in ok),
        rebuilt=len(built),rebuild_wins=sum(int(r["rebuilt_p"])*100>=int(r["reinvest_p"])*105 for r in built),
        rebuild_losses=sum(int(r["rebuilt_p"])*100<=int(r["reinvest_p"])*95 for r in built),
        rebuild_moves=med(int(r["rebuilt_swipes"])-int(r["base_swipes"]) for r in built),
        direct_wins=sum(int(r["direct"])*100>=int(r["base_direct"])*105 for r in ok),
        direct_losses=sum(int(r["direct"])*100<=int(r["base_direct"])*95 for r in ok),
        rebuild_direct_wins=sum(int(r["rebuilt_direct"])*100>=int(r["reinvest_direct"])*105 for r in built),
        rebuild_direct_losses=sum(int(r["rebuilt_direct"])*100<=int(r["reinvest_direct"])*95 for r in built),
        effect_direct_wins=sum(int(r["direct"])*100>=int(r["muted_direct"])*105 for r in ok),
        direct_delta_pct=med((int(r["direct"])/int(r["base_direct"])-1)*100 for r in ok),
        hits=med(int(r["hits"]) for r in ok),
        effect_wins=sum(int(r["paid"])>int(r["muted_p"]) for r in ok),
        moves=med(int(r["swipes"])-int(r["base_swipes"]) for r in ok),
        fever=med(int(r["fever"])-int(r["base_fever"]) for r in ok),
        triples=med(int(r["triples"])-int(r["base_triples"]) for r in ok))
totals=[summary(p,name,n,m) for p in ["all"]+profiles for name,n in [("all",0)]+list(product(sets,[1,2])) for m in ["replace","preserve"]]
assert all(sum(r[k] for k in ["no_app","level","rank","budget","slots","equipped"])==r["samples"] for r in totals)
save("summary",totals)
save("windows",raw)
print(len(groups),"matched sessions",len(raw),"branches")
