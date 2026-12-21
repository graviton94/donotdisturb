"""Summarize paired 15-minute sessions. P ratios never pool unrelated saves."""
import csv
import sys
from statistics import median

with open(sys.argv[1]) as src:
    rows=list(csv.DictReader(src))
cols=list(rows[0])[5:]
assert len(rows)==990
for r in rows:
    for c in cols:
        r[c]=int(r[c])
    assert 0<=r['added']<=5000*r['starts']
    assert 0<=r['paused']<=6000*r['feverMoves']
    assert r['paused']==0 or r['mode']=='clock'
    assert r['moves']>=r['high'] and r['moves']>=r['triples']
    assert r['direct']>0
for deck,n in [('early',30),('original',40),('small',40)]:
    def group(m,p):
        a={(r['profile'],r['day']):r for r in rows if r['deck']==deck and r['mode']==m and r['policy']==p}
        assert len(a)==n
        return a
    for m in ['base','skill','clock']:
        for p in ['random','hint','plan']:
            a=group(m,p)
            base=group('base',p)
            hint=group(m,'hint')
            def total(c):
                return sum(r[c] for r in a.values())
            def ratio(control):
                return round(median(r['direct']/control[k]['direct'] for k,r in a.items()),3)
            print(deck,m,p,'moves',total('moves'),'direct vs base/hint',ratio(base),ratio(hint),
                  'peak',median(r['peak'] for r in a.values()),'20+%',round(100*total('high')/total('moves'),1),
                  'fever',total('starts'),total('feverMoves'),round(total('feverMoves')/max(1,total('starts')),2),
                  'miss hold setup double nested',*[total(f) for f in ('misses','holds','setup','double','nested')])

if len(sys.argv)>2:
    def key(r):
        return tuple(r[c] for c in ('profile','day','deck','mode','policy'))
    with open(sys.argv[2]) as src:
        reference={key(r):r for r in csv.DictReader(src)}
    assert len(reference)==len(rows) and set(reference)=={key(r) for r in rows}
    for r in rows:
        if r['mode']=='base':
            assert all(int(reference[key(r)][c])==r[c] for c in cols)
    print('base unchanged',sum(r['mode']=='base' for r in rows))
    for deck in ('early','original','small'):
        for policy in ('random','hint','plan'):
            batch=[r for r in rows if r['mode']=='clock' and r['deck']==deck and r['policy']==policy]
            ratios=[r['direct']/int(reference[key(r)]['direct']) for r in batch]
            print(deck,policy,'v2/v1 median',round(median(ratios),3),
                  'gte 1%',sum(x>=1.01 for x in ratios),'lte -1%',sum(x<=.99 for x in ratios))
