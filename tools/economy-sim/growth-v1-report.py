"""Validate complete runs, including daily currency conservation; never drop censored runs."""
import csv
import sys
from pathlib import Path
from statistics import median

if not __debug__:
    raise SystemExit("Ledger checks require Python assertions")

root, charges, out = map(Path, sys.argv[1:])
out.mkdir(exist_ok=True, parents=True)
profiles = ("Free", "Ads", "Pass", "Spend30", "Spend100")


def read(file):
    with file.open(encoding="utf-8") as f:
        return list(csv.DictReader(f))


def write(name, rows):
    with (out / name).open("w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=list(rows[0]), lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)


def mid(rows, key):
    xs = [float(row[key]) for row in rows if row[key] != ""]
    return round(median(xs), 4) if xs else ""


def check_ledger(rows, profile, seed):
    assert [int(row["day"]) for row in rows] == list(range(1, 85))
    for row in rows:
        assert (row["profile"],int(row["seed"])) == (profile,seed)
        assert int(row["free"]) + int(row["paid"]) == sum(int(row[k]) for k in ("star_data","other_data","wallet"))
        assert int(row["issued"]) == int(row["used"]) + int(row["left"])
        assert all(int(row[k]) >= 0 for k in ("wallet","left","star_data","other_data"))


fever = []
for bp in (0,6,12,24):
    trials = read(charges / str(bp) / "vouchers.csv")
    assert len(trials) == 384
    data = {(row["anchor"],int(row["seed"]),row["policy"]):row for row in trials if row["minutes"] == "60"}
    assert len(data) == 192
    for app in ("ai","search","green"):
        for seed in range(1,9):
            base, star = (data[app,seed,p] for p in ("save","single"))
            assert base["deck"] == star["deck"] and int(base["left"])-int(star["left"]) == 10
            a,b = int(base["first_fever_swipe"]),int(star["first_fever_swipe"])
            assert min(a,b) > 0
            fever.append(dict(bp=bp,app=app,seed=seed,base=a,upgrade=b,saved=a-b))
    group = fever[-24:]
    print(bp, sum(x["saved"]>0 for x in group), mid(group,"saved"))
write("fever.csv",fever)

manifest = (root / "parameters.txt").read_text()
assert manifest.strip() == (
    "schema=9;days=84;seeds=[1, 2, 3, 4, 5, 6, 7, 8];profiles=[Free, Ads, Pass, Spend30, Spend100];"
    "sessions=4;minutes=15;input=Best;deck=Synergy;tuning=;rules=;player=roi;reset=threshold;"
    "syncAfterReset=false;preset=growthV1;chainBp=12")
baseline = read(Path(__file__).resolve().parents[2] / "docs/balance/growth-path-data/runs.csv")
runs, summary, ledger = [], [], []
for profile in profiles:
    block = []
    for i in range(1,9):
        prefix = root / f"{profile}-{i}"
        daily = read(prefix.with_suffix(".daily.csv"))
        assert len(daily) == 84 and daily[-1]["day"] == "84"
        balances = read(prefix.with_suffix(".balances.csv"))
        check_ledger(balances,profile,i)
        assert all((x["profile"],int(x["seed"]),int(x["day"])) == (profile,i,d)
                   for d,x in enumerate(daily,1))
        ledger.extend(balances)
        row, = read(prefix.with_suffix(".path.csv"))
        assert row["profile"] == profile and int(row["seed"]) == i
        assert row["issued"] == "40" and row["spent"] == balances[-1]["used"]
        milestones = {m["milestone"]: m["day"] for m in read(prefix.with_suffix(".milestones.csv"))}
        resets = [r for r in read(prefix.with_suffix(".prestige.csv")) if r["kind"]=="reset"]
        block.append(dict(**row, **milestones, log10=daily[-1]["cumulative_log10"], peak=daily[-1]["peak"],
                          resets=daily[-1]["resets"],syncs=daily[-1]["syncs"],
                          early=mid(resets[:4],"run_active_minutes"),late=mid(resets[12:],"run_active_minutes"),
                          equipped=sum(int(r["equipped_swipes"]) for r in read(prefix.with_suffix(".sets.csv")))))
    runs.extend(block)
    for group, rows in (("pathTen",[r for r in baseline if r["profile"]==profile and r["arm"]=="plus"]),("growthV1",block)):
        assert len(rows)==8
        summary.append(dict(arm=group,profile=profile,**{k:mid(rows,k) for k in ("tier5","tier6","sync","peak","log10")},
            **{k:sum(bool(r[k]) for r in rows) for k in ("last_app","first_five","mutation_ready")},
            sets=sum(int(r["equipped"])>0 for r in rows),blocked=sum(int(r["all_owned_cap"]) for r in rows)))
# Different account strategies can change the move stream. These are outcome
# comparisons, not a test of the benefit multiplier on identical inputs.
paired = []
for name, group in (("pathTen",[r for r in baseline if r["arm"]=="plus"]),("growthV1",runs)):
    index = {(r["profile"],int(r["seed"])):r for r in group}
    assert len(index) == 40
    for lo,hi in zip(profiles,profiles[1:]):
        for seed in range(1,9):
            a,b = (index[p,seed] for p in (lo,hi))
            paired.append(dict(arm=name,lower=lo,higher=hi,seed=seed,
                delta_log10=float(b["log10"])-float(a["log10"]),
                delta_peak=int(b["peak"])-int(a["peak"]),
                delta_tier5_days=float(b["tier5"])-float(a["tier5"])))
write("pairs.csv",paired)
write("accounts.csv",runs)
write("summary.csv",summary)
write("balances.csv",ledger)
for r in summary:
    print(*r.values())
print("rank checks",sum(int(r["checks"]) for r in runs),"early",mid(runs,"early"),"late",mid(runs,"late"))
