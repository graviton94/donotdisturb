"""Score choices without treating every player's objective as lifetime income."""
import csv
from pathlib import Path
from statistics import median
import sys

root=Path(sys.argv[1])
profiles=['Free','Ads','Pass','Spend30','Spend100']
policies=['Now','Stars','Reserve','Tickets']
days=[7,14,28,56,84]

def load(name,seeds):
    with (root/(name+'.csv')).open() as f:
        rows=list(csv.DictReader(f))
    by_key={(r['profile'],int(r['seed']),r['policy'],int(r['day'])):r for r in rows}
    assert len(by_key)==len(rows)==len(profiles)*seeds*len(policies)*len(days)
    for p in profiles:
        for seed in range(1,seeds+1):
            for policy in policies:
                prev={}
                for day in days:
                    r=by_key[p,seed,policy,day]
                    assert r['preset']==str(name in ('preset','focus')).lower()
                    for k in ('swipes','triples','nine','syncs','resets','star_cost','units','set_uses','top_uses','battery','rescue','boost'):
                        assert int(r[k])>=int(prev.get(k,0))
                    for k in ('low','top','worn_low','worn_top'):
                        assert not r[k] or 1<=int(r[k])<=day
                        if prev.get(k):
                            assert prev[k]==r[k]
                    for start,end in [('low','worn_low'),('top','worn_top'),('low','top')]:
                        assert not r[end] or (r[start] and int(r[start])<=int(r[end]))
                    assert int(r['nine'])<=int(r['triples'])<=int(r['swipes'])
                    assert int(r['top_uses'])<=int(r['set_uses'])<=int(r['triples'])
                    cost=sum(int(r[k])*n for k,n in [('boost',40),('rescue',10),('battery',10)])
                    assert cost+int(r['star_cost'])+int(r['balance'])==int(r['free'])+int(r['bought'])
                    assert policy!='Stars' or cost==0
                    assert policy!='Tickets' or int(r['star_cost'])==0
                    r['consumables']=cost
                    r['nine_per_100']=100*int(r['nine'])/int(r['swipes'])
                    prev=r
    return by_key

def med(values):
    return round(median(values),4) if values else ''

def write(name,rows):
    with (root/(name+'.csv')).open('w',newline='') as f:
        w=csv.DictWriter(f,fieldnames=rows[0],lineterminator='\n')
        w.writeheader()
        w.writerows(rows)

a=load('auto',8)
b=load('preset',1)
c=load("focus",1)
table=[]
for day in days:
    for profile in ['all']+profiles:
        for policy in policies:
            subset=[r for (p,s,m,d),r in a.items() if d==day and m==policy and profile in ('all',p)]
            out=dict(day=day,profile=profile,policy=policy,n=len(subset))
            for k in ('low','worn_low','top','worn_top','last_app','first_sync'):
                hit=[float(r[k]) for r in subset if r[k]]
                out[k]=len(hit)
                out[k+'_day']=med(hit)
            for k in ('set_uses','top_uses','swipes','nine','nine_per_100','resets','syncs','log_p','star_cost','units','units_left','consumables','balance','battery','boost','rescue'):
                out[k]=med([float(r[k]) for r in subset])
            table.append(out)
write('summary',table)

def cmp(left,right,name):
    result=dict(comparison=name,pairs=len(left))
    for k in ('log_p','swipes','nine','nine_per_100','syncs','resets','set_uses','balance'):
        diff=[float(x[k])-float(y[k]) for x,y in zip(left,right)]
        result[k]=med(diff)
        result[k+'_up']=sum(d>0 for d in diff)
        result[k+'_down']=sum(d<0 for d in diff)
    for k in ('low','worn_low','top','last_app'):
        def time(r):
            return float(r[k]) if r[k] else float('inf')
        result[k+'_earlier']=sum(time(x)<time(y) for x,y in zip(left,right))
        result[k+'_later']=sum(time(x)>time(y) for x,y in zip(left,right))
    return result

pairs=[]
for m in policies:
    keys=[k for k in a if k[2]==m and k[3]==84]
    if m!='Now':
        pairs.append(cmp([a[k] for k in keys],[a[p,s,'Now',d] for p,s,_,d in keys],m+'-Now'))
keys=[k for k in b if k[3]==84]
pairs.append(cmp([b[k] for k in keys],[a[k] for k in keys],'preset-auto'))
pairs.append(cmp([c[k] for k in keys],[b[k] for k in keys],"focus-preset"))
write('pairs',pairs)

# First point of failure in a focused build, using the highest observed app rank.
blockers=[]
for k in keys:
    r=c[k]
    ranks=list(map(int,r['peak_ranks'].split('-')))
    def gate(required,earned,worn):
        if r[worn]:
            return 'equipped'
        if r[earned]:
            return 'deck'
        for app,rank,n in zip(('game_match','mail','tube'),ranks,required):
            if rank==0:
                return 'unowned_'+app
            if rank<n:
                return 'rank_'+app
        return 'eligible_not_completed'
    blockers.append(dict(profile=k[0],policy=k[2],low=gate([35,35],'low','worn_low'),
                         top=gate([80,55,55],'top','worn_top'),stars=r['stars'],
                         peak_ranks=r['peak_ranks'],focused_steps=r['focus_steps']))
write('blockers',blockers)

# Quote only: all prerequisites satisfied, no calendar or income assumption.
# One step is entirely data or entirely vouchers, never a fractional cash equivalent.
with (Path(__file__).resolve().parents[2]/'docs/balance/commerce-path-data/sinks.csv').open() as f:
    prices={(int(r['tier']),int(r['step'])):(int(r['units']),int(r['data']))
            for r in csv.DictReader(f) if r['id']=='star'}
apps=[('game_match',3),('mail',9),('tube',10)]
path=[0,1,0,1,0,1,2,2,2,1,2,0,0]
quotes=[]
for tier,steps in [('low',6),('top',13)]:
    costs=[]
    for pos,i in enumerate(path[:steps]):
        app,t=apps[i]
        n=path[:pos+1].count(i)
        costs.append((app+'_'+str(n),*prices[t,n]))
    for profile in profiles:
        issued={int(r['units'])+int(r['units_left']) for r in a.values() if r['day']=='84' and r['profile']==profile}
        for budget in sorted(issued):
            # Each exact spent-unit count keeps the cheapest path.
            states={0:(0,())}
            left=budget
            greedy=0
            for label,units,price in costs:
                if units<=left:
                    left-=units
                else:
                    greedy+=price
                new={}
                for spent,(cash,ids) in states.items():
                    for total,route in [(spent,(cash+price,ids+(label,))),(spent+units,(cash,ids))]:
                        if total<=budget and (total not in new or route<new[total]):
                            new[total]=route
                states=new
            cash,used,ids=min((p,n,ids) for n,(p,ids) in states.items())
            assert cash<=greedy and sum(u for label,u,p in costs if label not in ids)==used
            assert sum(p for label,u,p in costs if label in ids)==cash
            quotes.append(dict(tier=tier,profile=profile,issued=budget,used=used,unspent=budget-used,
                all_units=sum(n for _,n,_ in costs),all_data=sum(p for _,_,p in costs),
                first_fit_data=greedy,min_data=cash,saved=greedy-cash,data_steps='|'.join(ids)))
write('tender',quotes)
