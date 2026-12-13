"""Paired 15-minute effects, conditional on a paid use actually taking place."""
import csv
import sys
from pathlib import Path
from statistics import median

root=Path(sys.argv[1])
def load(name):
    with (root/name).open() as f:
        return list(csv.DictReader(f))
def key(r):
    return r['profile'],r['seed'],r['band'],r['checkpoint']
a=load('advice.csv')
resets=load('reset.csv')
assert len(set(map(key,resets)))==len(resets)==160
assert all(not int(r['options']) or r['eligible']=='true' for r in resets)
base={key(r):r for r in a if r['mode']=='Save'}
assert sum(k[-1]=='ten' for k in base)==160
assert len({(key(r),r['mode']) for r in a})==len(a)
for r in a:
    b=base[key(r)]
    if r['spent']=='0':
        assert all(r[k]==b[k] for k in b if k!='mode')
    if r['protected_source']=='Data':
        price={'Rescue':10,'Battery':10,'Boost':40}[r['protected']]
        assert int(r['balance'])-price>=int(r['reserve'])
    if r['pick']=='Rescue':
        assert int(r['filter'])<10 and int(r['ends'])>=2
def med(v):
    return round(median(v),3) if v else ''
report=[]
for checkpoint,modes in [('ten',['Rescue','Boost']),('empty',['Battery'])]:
    for rank in ['0','30','all']:
        cohort={i for i,r in base.items() if i[-1]==checkpoint and rank in ('all',r['filter'])}
        for mode in modes:
            cases=[r for r in a if key(r) in cohort and r['mode']==mode]
            assert len(cases)==len(cohort)
            for policy in ['unfiltered','advice','reserve']:
                pick,source=('protected','protected_source') if policy=='reserve' else ('pick','source')
                selected=[r for r in cases if policy=='unfiltered' or (r[pick]==mode and r[source]=='Data')]
                charged=[r for r in selected if int(r['spent'])]
                def diff(field):
                    return [int(r[field])-int(base[key(r)][field]) for r in charged]
                gain=[100*(int(r['p'])-int(base[key(r)]['p']))/int(base[key(r)]['p']) for r in charged]
                report.append(dict(checkpoint=checkpoint,rank=rank,policy=policy,item=mode,n=len(cases),
                    selected=len(selected),charged=len(charged),data=sum(int(r['spent']) for r in charged),
                    p_pct=med(gain),p_down=sum(x<0 for x in gain),swipes=med(diff('swipes')),
                    bursts=med(diff('bursts')),triples=med(diff('triples')),
                    earlier=sum(bool(r['goal_ms']) and (not base[key(r)]['goal_ms'] or
                        int(r['goal_ms'])<int(base[key(r)]['goal_ms'])) for r in charged)))
with (root/'summary.csv').open('w',newline='') as f:
    w=csv.DictWriter(f,fieldnames=report[0],lineterminator='\n')
    w.writeheader()
    w.writerows(report)
