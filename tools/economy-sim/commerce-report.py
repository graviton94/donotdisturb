"""Audit the commerce pilot against the frozen PathTen cohort."""
import csv
import sys
from pathlib import Path
from statistics import median

raw, out, plus, focus = map(Path,sys.argv[1:])
old = Path(__file__).resolve().parents[2] / 'docs/balance/growth-path-data/runs.csv'

def read(p):
    with p.open() as f:
        return list(csv.DictReader(f))

def write(name, rows):
    with (out / name).open('w', newline='') as f:
        writer = csv.DictWriter(f,fieldnames=list(rows[0]),lineterminator='\n')
        writer.writeheader()
        writer.writerows(rows)

plans = {'Free': None,'Ads': None,'Pass':'basic','Spend30':'turbo','Spend100':'ultra'}
prices = {r['id']:r for r in read(out/'catalog.csv') if r['claims']==r['max_claims']}
baseline = {(r['profile'],r['seed']):r for r in read(old) if r['arm']=='plus'}
assert len(baseline)==40
rows, totals, compare = [], [], []
for (p, seed), b in baseline.items():
    name = f'{p}-{seed}'
    prefix = (plus if plans[p] else raw) / name
    ledger = read(prefix.with_suffix('.balances.csv'))
    daily = read(prefix.with_suffix('.daily.csv'))
    assert len(ledger)==len(daily)==84
    days = {r['milestone']:r['day'] for r in read(prefix.with_suffix('.milestones.csv'))}
    offer = prices.get(plans[p])
    for i,(r,game) in enumerate(zip(ledger,daily),1):
        assert (r['profile'], r['seed'],int(r['day']))==(p,seed,i)
        assert int(r['free'])+int(r['paid'])==int(r['wallet'])+int(r['star_data'])+int(r['other_data'])
        cycles=(i+29)//30
        data = cycles*int(offer['data_now'])+i*int(offer['daily_data']) if offer else 0
        units = cycles*int(offer['units_now']) if offer else 0
        attendance=sum((2 if day==1 else 3 if day==10 else 5 if day in (20,30) else 0)
                       for day in (j%30+1 for j in range(i)))
        assert data==int(r['paid']) and units+attendance==int(r['issued'])==int(r['left'])+int(r['used'])
        if i in (7,30,60,84):
            rows.append(dict(**r,won=cycles*int(offer['won']) if offer else 0,
                             log10=game['cumulative_log10'],peak=game['peak']))
    if not offer:
        assert daily[-1]['cumulative_log10']==b['log10'] and days['tier6']==b['tier6']
    original = read((raw/name).with_suffix('.daily.csv'))
    assert len(original)==84
    original_bal = read((raw/name).with_suffix('.balances.csv'))
    assert len(original_bal)==84
    assert all(x['issued']==y['issued'] and x['paid']==y['paid'] for x,y in zip(ledger,original_bal))
    compare.append(dict(profile=p,seed=seed,no_oc_log=original[-1]['cumulative_log10'],
                        no_oc_five=original_bal[-1]['five'],old_log=b['log10'],new_log=daily[-1]['cumulative_log10'],
                        old_tier6=b['tier6'],new_tier6=days['tier6'],old_last=b['last_app'],new_last=days['last_app'],
                        old_five=b['first_five'],new_five=read(prefix.with_suffix('.path.csv'))[0]['first_five']))
for p in plans:
    for day in [7,30,60,84]:
        group = [r for r in rows if r['profile']==p and int(r['day'])==day]
        assert len(group)==8
        totals.append(dict(profile=p,day=day,**{k:round(median(float(x[k]) for x in group),4)
                     for k in group[0] if k not in ('profile','day','seed')}))
write('accounts.csv',rows)
write('medians.csv',totals)
write('paired.csv',compare)

target = []
for p in ('Pass','Spend30','Spend100'):
    for seed in (1,2):
        name = f'{p}-{seed}'
        for policy, folder in [('normal',plus),('focus',focus)]:
            b = read((folder/name).with_suffix('.balances.csv'))[-1]
            path, = read((folder/name).with_suffix('.path.csv'))
            stars = {r['app']:r['stars'] for r in read((folder/name).with_suffix('.stars.csv'))}
            assert int(b['issued']) == int(b['left']) + int(b['used'])
            assert int(b['free'])+int(b['paid'])==int(b['star_data'])+int(b['other_data'])+int(b['wallet'])
            target.append(dict(profile=p,seed=seed,policy=policy,paid=b['paid'],issued=b['issued'],
                    monster=stars.get('game_monster',0),first_five=path['first_five'],
                    ready=path['mutation_ready'],three_plus=b['three_plus'],five=b['five'],
                    log10=read((folder/name).with_suffix('.daily.csv'))[-1]['cumulative_log10']))
        assert all(target[-1][k]==target[-2][k] for k in ('paid','issued'))
write('focus.csv',target)

# A stage uses either the full data price or the full ticket price. Never mix inside a stage.
sinks = {(int(r['tier']),int(r['step'])):(int(r['data']),int(r['units']))
         for r in read(out/'sinks.csv') if r['id']=='star'}
curves = read(old.parents[1]/'star-evolution-data/curves.csv')
tiers = {r['app']:int(r['tier']) for r in curves}
goals = {'tier10': [(10,5)],'monster':[(tiers['game_monster'],5)]}
for key, ids in [('cascade',['game_match','mail','tube']), ('ignition',['settings','game_arena','green']),
                 ('firewall',['flash','secret','phone'])]:
    goals[key] = list(zip(map(tiers.get,ids),(5,4,4)))
routes=[]
for name,apps in goals.items():
    costs=[sinks[tier,n] for tier,end in apps for n in range(1,end+1)]
    frontier={0:0}
    for data,units in costs:
        nxt={}
        for u,d in frontier.items():
            for x,y in ((u,d+data),(u+units,d)):
                nxt[x]=min(nxt.get(x,y),y)
        frontier=nxt
    for profile in plans:
        for day in (30,84):
            q=[r for r in rows if r['profile']==profile and int(r['day'])==day]
            # Before discretionary spending, reserve each player's observed non-star purchases.
            short=[max(0,min(d for u,d in frontier.items() if u<=int(r['issued']))-
                       (int(r['free'])+int(r['paid'])-int(r['other_data']))) for r in q]
            routes.append(dict(goal=name,profile=profile,day=day,data_only=frontier[0],units_only=max(frontier),
                               funded=sum(x==0 for x in short),median_short=median(short)))
write('budgets.csv',routes)
