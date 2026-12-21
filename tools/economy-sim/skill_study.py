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
