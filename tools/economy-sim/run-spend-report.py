"""Validate paired observations and summarize only confirmed purchases."""
import csv
import sys
from pathlib import Path
from statistics import median

root = Path(sys.argv[1])
def read(name):
    with (root / (name+'.csv')).open() as f:
        return list(csv.DictReader(f))

def key(r):
    return r['profile'],r['seed'],r['band']

rows = read('sessions')
profiles = ['Free','Ads','Pass','Spend30','Spend100']
expected = {(p,str(s),str(b)) for p in profiles for s in range(1,9) for b in [2,14,35,70]}
base = {key(r):r for r in rows if r['mode']=='Save'}
assert set(base)==expected and len(rows)==len(base)*5
warps,resets=read('warps'),read('resets')
for table in [warps,resets]:
    assert len({key(r) for r in table})==len(table)==len(expected)
    assert all(key(r) in expected for r in table)
for r in rows:
    a = base[key(r)]
    if int(r['spent']) == 0:
        assert all(a[k]==r[k] for k in r if k!='mode')
    else:
        assert int(r['spent'])<=int(r['balance'])
        if r['mode']=='Rescue':
            assert int(r['first_extra_bursts'])>0
        if r['mode'] in ('Boost','Surge','Rescue'):
            assert int(r['first_extra_p'])>0
for r in warps:
    if r['bought']=='true':
        assert 0<int(r['gap'])<=int(r['quote']) and int(r['balance'])>=80
for r in resets:
    if r['boosted']:
        assert int(r['boosted'])>int(r['files']) and int(r['balance'])>=150

summary=[]
def med(a):
    return round(median(a),3) if a else ''
for p in ['all']+profiles:
    for mode,cost in [('Rescue',10),('Surge',5),('Boost',40),('Battery',10)]:
        cases=[r for r in rows if r['mode']==mode and p in ('all',r['profile'])]
        assert len(cases)==len({key(r) for r in cases})==(160 if p=='all' else 32)
        paid=[r for r in cases if int(r['spent'])]
        assert all(int(r['spent'])==cost for r in paid)
        def change(col):
            return [int(r[col])-int(base[key(r)][col]) for r in paid]
        gain=[100*(int(r['wallet_gain'])-int(base[key(r)]['wallet_gain']))/int(base[key(r)]['wallet_gain']) for r in paid]
        summary.append(dict(profile=p,mode=mode,cost=cost,samples=len(cases),
            funded=sum(int(r['balance'])>=cost for r in cases),charged=len(paid),
            first_extra_bursts=med([int(r['first_extra_bursts']) for r in paid]),
            extra_swipes=med(change('swipes')),extra_triples=med(change('triples')),
            extra_bursts=med(change('bursts')),spam_ends_delta=med(change('spam_ends')),
            fever_swipes_delta=med(change('fever_swipes')),gain_pct=med(gain),
            up=sum(x>0 for x in gain),down=sum(x<0 for x in gain),
            goal_earlier=sum(bool(r['goal_ms']) and (not base[key(r)]['goal_ms'] or
                int(r['goal_ms'])<int(base[key(r)]['goal_ms'])) for r in paid),
            remaining_ms=med([int(r['remaining_ms']) for r in paid])))
with (root/'summary.csv').open('w',newline='') as f:
    w=csv.DictWriter(f,fieldnames=summary[0],lineterminator='\n')
    w.writeheader()
    w.writerows(summary)

targets=[]
for p in ['all']+profiles:
    w=[r for r in warps if p in ('all',r['profile'])]
    b=[r for r in resets if p in ('all',r['profile'])]
    bought=[r for r in w if r['bought']=='true']
    timed=[int(r['elapsed_ms']) for r in bought if r['natural']=='purchase']
    levels=[int(r['boost_levels'])-int(r['levels']) for r in b if r['boosted']]
    targets.append(dict(profile=p,samples=len(w),warp_funded=sum(int(r['balance'])>=80 for r in w),
        warp_covers=sum(int(r['quote'])>=int(r['gap']) for r in w),warp_bought=len(bought),
        natural_bought=len(timed),saved_ms=med(timed),under_minute=sum(t<60000 for t in timed),
        reset_funded=sum(int(r['balance'])>=150 for r in b),reset_paid=len(levels),
        extra_levels=med(levels),more_levels=sum(n>0 for n in levels),same_levels=levels.count(0),
        fewer_levels=sum(n<0 for n in levels)))
with (root/'targets.csv').open('w',newline='') as f:
    w=csv.DictWriter(f,fieldnames=targets[0],lineterminator='\n')
    w.writeheader()
    w.writerows(targets)

# Use paired rows, never pool raw P across different progression levels.
trace = read('shield')
pairs = {(key(r),r['phase'],r['mode']):r for r in trace}
eligible = {key(r) for r in rows if r['mode']=='Rescue' and int(r['spent'])}
assert len(pairs)==len(trace)==8*len(eligible)
for r in rows:
    i = key(r)
    if i not in eligible or r['mode'] not in ('Rescue','Save'):
        continue
    total = pairs[i,'total',r['mode']]
    for a,b in [('wallet_gain','p'),('swipes','swipes'),('bursts','bursts'),('capped','capped')]:
        assert int(total[b])==int(r[a])
    for phase in ['first','shield','after','total']:
        t = pairs[i,phase,r['mode']]
        assert int(t['cells'])==int(t['spam_cells'])+int(t['other_cells'])
    if r['mode']=='Rescue':
        for col,diff in [('p','first_extra_p'),('bursts','first_extra_bursts')]:
            assert int(pairs[i,'first','Rescue'][col])-int(pairs[i,'first','Save'][col])==int(r[diff])
        assert int(pairs[i,'shield','Rescue']['spam_ends'])==0

def value(i,phase,mode,k):
    return int(pairs[i,phase,mode][k])

def delta(i,phase,k):
    return value(i,phase,'Rescue',k)-value(i,phase,'Save',k)

stats=[]
for cohort,ids in [('all',eligible),('loss15', {i for i in eligible if delta(i,'total','p')<0})]:
    for phase in ['first','shield','after','total']:
        for k in ['swipes','cells','spam','spam_cells','spam_cells_no_burst','other_cells','burst_moves',
                  'bursts','triples','spam_ends','auto_removed','fever','p','fever_p','peak_p','capped']:
            ds=[delta(i,phase,k) for i in ids]
            def volume(mode):
                return sum(value(i,phase,mode,k) for i in ids) if k not in ('p','fever_p','peak_p','capped') else ''
            change=[100*delta(i,phase,k)/value(i,phase,'Save',k) for i in ids if value(i,phase,'Save',k)]
            stats.append(dict(cohort=cohort,phase=phase,metric=k,n=len(ds),base_sum=volume('Save'),
                rescue_sum=volume('Rescue'),up=sum(v>0 for v in ds),equal=ds.count(0),down=sum(v<0 for v in ds),
                median_delta=med(ds) if volume('Save')!='' else '',nonzero_base=len(change),median_pct=med(change)))
with (root/'shield-summary.csv').open('w',newline='') as f:
    w=csv.DictWriter(f,fieldnames=stats[0],lineterminator='\n')
    w.writeheader()
    w.writerows(stats)
