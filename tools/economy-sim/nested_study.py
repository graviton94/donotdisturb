"""Validate and summarize natural nested pairs without pooling currencies."""
import csv
import sys
from pathlib import Path

def key(r):
    return r['profile'], r['day'], r['deck']

root = Path(__file__).resolve().parents[2]/'docs/balance/relay-forecast-data'
with open(root/'relay-echo.csv') as f:
    prior = {key(r):r for r in csv.DictReader(f) if r['mode']=='base'}
with open(sys.argv[1]) as f:
    rows=list(csv.DictReader(f))
assert len(rows)==220
for d,n in [('early',30),('original',40),('small',40)]:
    def group(mode):
        return {key(r):r for r in rows if r['deck']==d and r['mode']==mode}
    a,b = group('base'),group('nested')
    assert len(a)==len(b)==n and a.keys()==b.keys()
    if d!='early':
        for k,r in a.items():
            assert all(r[f]==prior[k][f] for f in ('moves','wins','triples','blank','bursts','direct'))
    for g in [a,b]:
        def total(k):
            return sum(int(r[k]) for r in g.values())
        assert all(0<=int(r['both'])<=int(r['inner'])<=int(r['second'])<=int(r['tried'])<=int(r['seen']) for r in g.values())
        print(d,'base' if g is a else 'nested',sum(int(r['seen'])>0 for r in g.values()),
              *[total(k) for k in list(rows[0])[4:-1]], round(100*total('triples')/total('moves'),3))
    print('direct up/down', *(sum(sign*(int(b[k]['direct'])-int(a[k]['direct']))>0 for k in a) for sign in (1,-1)))
