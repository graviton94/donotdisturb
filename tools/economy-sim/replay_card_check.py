"""Contrast policies within a saved state, never by pooling balances."""
import csv
from pathlib import Path
import sys
from collections import defaultdict
from statistics import median

root = Path(__file__).resolve().parents[2] / 'docs/balance'
data = Path(sys.argv[1]) if len(sys.argv)>1 else root/'decision-data/replay-card'

def records(file):
    with file.open() as f:
        yield from csv.DictReader(f)

def key(r):
    return (r['profile'],r.get('seed','1'),r['day'],r['deck'],r['reach'])

groups = defaultdict(dict)
for r in records(data/'windows.csv'):
    g = groups[key(r)]
    assert r['policy'] not in g
    g[r['policy']] = {k:int(r[k]) for k in 'moves copies boosted exits extra credit direct wallet level apps upgrades'.split()}

count=0
for old in records(root/'relay-forecast-data/copy-audit.csv'):
    new=groups[key(old)]['off' if old['exclude']=='true' else 'live']
    for k in ['moves','directP','walletP','level','support']:
        assert int(old[k]) == new[{'support':'credit','walletP':'wallet','directP':'direct'}.get(k,k)],(key(old),k)
    count+=1
assert count==320
for label,weekly in [('matched',True),('other days',False),('skill hints',None)]:
    pool=[g for k,g in groups.items() if (("hint" in g) if weekly is None else (int(k[2])%7==0)==weekly)]
    assert len(pool)==(280 if weekly is None else 160 if weekly else 480)
    print(label,len(pool))
    for name in (['hint','hintPlay','hintMiss','random','randomMiss'] if weekly is None else ['live','off','exit','tenth','half','play'] if weekly else ['live','exit','tenth','play']):
        control = 'random' if name.startswith('random') else 'hint' if weekly is None else 'live'
        pairs=[(g[control],g[name]) for g in pool]
        if name=='hintMiss':
            assert all(a==b for a,b in pairs), 'a hint lost protection'
        print(name, 'moves copies boosted exits', *(sum(b[f] for a,b in pairs) for f in ['moves','copies','boosted','exits']))
        for f in ['wallet','level','apps','upgrades']:
            diffs=[b[f]-a[f] for a,b in pairs]
            if f=='wallet':
                pct=[100*(b[f]-a[f])/a[f] for a,b in pairs]
                print('wallet % min median max, -1% +1%', *(round(v,4) for v in (min(pct),median(pct),max(pct))),sum(v<=-1 for v in pct),sum(v>=1 for v in pct))
            elif any(diffs):
                print(f,'down/up',sum(d<0 for d in diffs),sum(d>0 for d in diffs))
        relative=[b['extra']/a['extra'] for a,b in pairs if a['extra']]
        if relative:
            print('extra ratio median', round(median(relative),4),'smaller',sum(i<1 for i in relative),len(relative))
for profile,day,names,move in [('Pass','119',['live','off','play'],44),('Ads','130',['hint','hintPlay','hintMiss'],121)]:
    for name in names:
        trace=list(records(data/f'trace-{profile}-{day}-1-{name}.csv'))
        row=groups[profile,'1',day,'original','0'][name]
        assert sum(int(r['net']) for r in trace if int(r['ms'])<900000)==row['wallet']
        assert all(int(b['wallet'])-int(a['wallet'])==int(b['net']) for a,b in zip(trace,trace[1:]))
        assert trace[move-2]['credit']!='0' and trace[move-1]['action']=='Otp'
        print(profile,day,name,'OTP level and last level',trace[move-1]['to'],trace[-1]['to'])
