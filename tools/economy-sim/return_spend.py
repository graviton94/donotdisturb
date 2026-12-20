"""Compare policies paired by simulated account, start day and deck."""
import csv
from statistics import median
import sys

with open(sys.argv[1]) as src:
    rows = list(csv.DictReader(src))
groups = {}
for row in rows:
    k = row['profile'], row['day'], row['deck']
    g = groups.setdefault(k, {})
    assert row['mode'] not in g
    g[row['mode']] = {f: int(v) for f,v in row.items() if f not in ('profile','day','deck','mode')}
assert len(groups)==80
for g in groups.values():
    assert len(g)==7 and len({r['opening'] for r in g.values()})==1
    for r in g.values():
        assert 0 <= r['enabled'] <= r['used'] <= r['successes']
        assert (r['first']==-1 and r['bought']==0) or 0<r['first']<=r['moves']
        assert r['wallet']>=0

def counts(values):
    return tuple(sum((v>0)-(v<0)==i for v in values) for i in (1,0,-1))

for deck in ('all','original','small'):
    batch = [g for k,g in groups.items() if k[-1]==deck or deck=='all']
    opened=[g['plan']['opening'] for g in batch]
    print(deck, 'opening median',median(opened),'positive',sum(x>0 for x in opened))
    for control,mode in [('hint','plan'),('plan','app0'),('plan','deck0'),('app0','app25'),('app0','app50'),('deck0','deck25')]:
        pairs=[(g[control],g[mode]) for g in batch]
        a,b=zip(*pairs)
        print(mode,'success/used/enabled/windows',*(sum(r[f] for r in b) for f in ('successes','used','enabled')),
              sum(r['enabled']>0 for r in b),'first faster/equal/slower',
              counts([(x['first'] if x['first']>0 else 1000)-(y['first'] if y['first']>0 else 1000) for x,y in pairs if max(x['first'],y['first'])>0]),
              'both miss',sum(max(x['first'],y['first'])<0 for x,y in pairs),
              'ranks',counts([y['bought']-x['bought'] for x,y in pairs]),
              'power',counts([y['power']-x['power'] for x,y in pairs]),
              'power >=1%',sum(y['power']*100>=x['power']*101 for x,y in pairs))
