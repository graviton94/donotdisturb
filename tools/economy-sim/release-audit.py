"""Growth edition acceptance report. Refuse incomplete cohorts and unreconciled balances."""
import csv
from decimal import Decimal
from pathlib import Path
from statistics import median
import sys

if not __debug__:
    raise RuntimeError("Enable assertions")
root, focused, mastery, out = map(Path,sys.argv[1:])
out.mkdir(exist_ok=True,parents=True)
profiles = ["Free","Ads","Pass","Spend30","Spend100"]
previous = Path(__file__).resolve().parents[2]/"docs/balance/growth-v1-data"

def read(path):
    with path.open(encoding="utf-8") as f:
        return list(csv.DictReader(f))

def write(name,rows):
    with (out/name).open("w",encoding="utf-8",newline="") as f:
        dest=csv.DictWriter(f,fieldnames=list(rows[0]),lineterminator="\n")
        dest.writeheader()
        dest.writerows(rows)

def mid(values):
    nums=[float(v) for v in values if v!=""]
    return round(median(nums),4) if nums else ""

def paired(rows):
    by={(x["profile"],int(x["seed"])):x for x in rows}
    assert len(by)==len(rows)==40
    for a,b in zip(profiles,profiles[1:]):
        for seed in range(1,9):
            lo,hi=by[a,seed],by[b,seed]
            yield dict(lower=a,higher=b,seed=seed,delta_log10=Decimal(str(hi["log10"]))-Decimal(str(lo["log10"])),
                       delta_peak=int(hi["peak"])-int(lo["peak"]),
                       delta_tier5_days=Decimal(hi["tier5"])-Decimal(lo["tier5"]))

def verify_balances(rows):
    assert len(rows)==84
    prev=[0]*6
    for day,x in enumerate(rows,1):
        assert x["day"]==str(day)
        free,paid,star,items,issued,used=[int(x[k]) for k in ("free","paid","star_data","other_data","issued","used")]
        now=[free,paid,star,items,issued,used]
        assert all(a>=b for a,b in zip(now,prev)), x
        assert free+paid-star-items==int(x["wallet"])>=0 and issued-used==int(x["left"])>=0, x
        prev=now

params=(root/"parameters.txt").read_text().strip()
for term in ["days=84;","sessions=4;minutes=15;input=Best;deck=Synergy","preset=growthV1;chainBp=12;deep=1;phoneGuard=1;counterBp=100;relay=[game_match, edit, game_dash]"]:
    assert term in params
# Only the two key members are needed to qualify for a first tier.
pairs={"cascade":("game_match","mail"),"ignition":("settings","game_arena"),
       "firewall":("flash","phone"),"relay":("game_match","edit")}
routes=[]
accounts=[]
balances=[]
milestones=[]
targeted=[]
advanced=[]
for profile in profiles:
    for seed in range(1,9):
        def load(kind):
            return read(root/f"{profile}-{seed}.{kind}.csv")
        days=load("daily")
        ledger=load("balances")
        assert len(days)==84 and all((x["profile"],int(x["seed"]),int(x["day"]))==(profile,seed,i)
                for group in (days,ledger) for i,x in enumerate(group,1))
        verify_balances(ledger)
        balances.extend(ledger)
        peak=days[-1]
        assert all(Decimal(b["cumulative_log10"])>=Decimal(a["cumulative_log10"]) for a,b in zip(days,days[1:]))
        prestige=load("prestige")
        resets=[x for x in prestige if x["kind"]=="reset"]
        syncs=[x for x in prestige if x["kind"]=="sync"]
        assert len(resets)==int(peak["resets"]) and len(syncs)==int(peak["syncs"])
        path,=load("path")
        assert path["spent"]==ledger[-1]["used"] and path["data_spent"]==ledger[-1]["star_data"]
        goals={m["milestone"]:m["day"] for m in load("milestones")}
        row=dict(**path,**goals,log10=peak["cumulative_log10"],peak=peak["peak"],resets=len(resets),syncs=len(syncs),
                 early=mid(r["run_active_minutes"] for r in resets[:4]),late=mid(r["run_active_minutes"] for r in resets[12:]),
                 equipped=sum(int(x["equipped_swipes"]) for x in load("sets")),
                 interval=mid(s["interval_days"] for s in syncs[1:]),
                 tail=(float(peak["cumulative_log10"])-float(days[-29]["cumulative_log10"]))/28,
                 last_gain=max(int(x["days_since_new_digit"]) for x in days[-28:]),
                 **{k:ledger[-1][k] for k in ("free","paid","other_data","wallet","stars","five")})
        stars={r["app"]:int(r["stars"]) for r in load("stars")}
        assert sum(stars.values())==int(row["stars"])
        for name,(a,b) in pairs.items():
            ar,br=stars.get(a,0),stars.get(b,0)
            routes.append(dict(profile=profile,seed=seed,route=name,a=a,b=b,star_a=ar,star_b=br,
                               missing_steps=max(0,3-ar)+max(0,3-br)))
        accounts.append(row)
        milestones.extend(days[i-1] for i in (7,14,28,56,84))
    rows=read(focused/f"{profile}-1-168.csv")
    assert [int(x["day"]) for x in rows]==[7,14,28,56,84,168]
    for x in rows:
        assert x["profile"]==profile and x["seed"]=="1" and x["day"]==x["checked_days"]
        assert int(x["retained"])==int(x["resets"])+int(x["syncs"])
        assert int(x["units"])+int(x["units_left"])==int(x["issued"])
        assert int(x["free"])+int(x["bought"])==int(x["star_cost"])+int(x["items_cost"])+int(x["balance"])
        assert 0<=int(x["upper_hits"])<=int(x["hits"])<=int(x["set_uses"])<=int(x["swipes"])
    targeted.extend(rows)
    final=read(mastery/f"{profile}-1-168.csv")
    assert len(final)==len(rows)
    for start,x in zip(rows,final):
        assert start["day"]==x["day"]==x["checked_days"] and x["profile"]==profile and x["seed"]=="1"
        assert x["low"]==start["low"] and x["top"]==start["top"]
        assert int(x["retained"])==int(x["resets"])+int(x["syncs"])
        assert int(x["units"])+int(x["units_left"])==int(x["issued"])
        assert int(x["free"])+int(x["bought"])==sum(int(x[k]) for k in ("star_cost","items_cost","research_cost","balance"))
        assert int(x["research_cost"])==(2000 if x["research_day"] else 0)
        assert 0<=int(x["trial_moves"])<=30
        if x["research_day"]:
            assert int(x["trial_day"])<=int(x["research_day"]) and int(x["trial_moves"])>0
            assert int(x["mutation_peak"])>=100 and x["mutation_stars"]=="5"
        if x["mastery_depth"]!="0":
            assert x["stars"]=="5-5-5" and int(x["mastery_moves"])>0
        if not x["top"]:
            assert all(start[k]==x[k] for k in start)
    advanced.extend(final)

old=read(previous/"accounts.csv")
summary=[]
for group,name in [(old,"previous"),(accounts,"release")]:
    for p in profiles:
        part=[x for x in group if x["profile"]==p]
        assert len(part)==8
        summary.append(dict(arm=name,profile=p,**{k:mid(x[k] for x in part) for k in ("tier5","tier6","peak","log10","sync","early","late","resets","syncs")},
            **{k:sum(x[k]!="" for x in part) for k in ("last_app","first_five","mutation_ready")},
            equipped=sum(int(x["equipped"])>0 for x in part)))
    print(name,"P reversals/ties",sum(x["delta_log10"]<0 for x in paired(group)),sum(x["delta_log10"]==0 for x in paired(group)))
write("summary.csv",summary)
write("accounts.csv",accounts)
write("daily-ledger.csv",balances)
write("milestones.csv",milestones)
write("routes.csv",routes)
write("pairs.csv",list(paired(accounts)))
write("focused.csv",targeted)
write("mastery.csv",advanced)
for x in advanced:
    if x["day"]=="168":
        print(x["profile"],*[x[k] for k in ("low","top","full_day","mastery_depth","trial_moves","research_day","research_moves","balance","largest_save")])
(out/"parameters.txt").write_text(params+"\n")
print("base totals",[(k,sum(int(x[k]) for x in accounts)) for k in ("checks","all_active_cap","all_owned_cap","issued","spent","free","paid","data_spent","other_data","wallet")])
print("focus",[(k,sum(int(x[k]) for x in targeted if x["day"]=="168")) for k in ("checked_days","retained","hits","upper_hits","deck_buys","battery","boost","items_cost","star_cost","tickets_used")])
print("peak save",max(int(x["largest_save"]) for x in targeted+advanced))
