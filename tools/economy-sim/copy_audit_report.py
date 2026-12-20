"""Match full production replays to the archived 15-minute windows before comparing arms."""
import csv
import sys
from collections import Counter
from pathlib import Path
from statistics import median


def read(path):
    with open(path) as f:
        return list(csv.DictReader(f))


def key(row):
    return tuple(row[k] for k in ('profile','day','deck','reach'))


def total(rows, field):
    return sum(int(row[field]) for row in rows)


root = Path(__file__).resolve().parents[2]
base = {key(r):r for r in read(root/'docs/balance/relay-forecast-data/windows.csv') if r['reach'] in ('0','5')}
sample = read(sys.argv[1])
normal = {key(r):r for r in sample if r['exclude']=='false'}
clean = {key(r):r for r in sample if r['exclude']=='true'}
assert len(base)==160 and len(sample)==320 and normal.keys()==clean.keys()==base.keys()
for k, r in normal.items():
    for field in ('directP','walletP','moves','won'):
        assert r['wins' if field=='won' else field]==base[k][field], (k,field)
print('Archived windows matched:',len(normal))
for deck in ('original','small'):
    for reach in ('0','5'):
        group = [r for k,r in normal.items() if k[2:]==(deck,reach)]
        print(deck,reach, {field:total(group,field) for field in
              'moves wins levelUps warnings hidden paid masked capped copies amplified'.split()})
for field in ('directP','walletP'):
    def change(k):
        a,b=int(normal[k][field]),int(clean[k][field])
        return (b-a)*100/a
    delta = [change(k) for k in base]
    print(field,'min/median/max %',min(delta),median(delta),max(delta),
          'abs >=1%',sum(abs(x)>=1 for x in delta),'abs >=50%',sum(abs(x)>=50 for x in delta))
print('Level deltas',Counter(int(clean[k]['level'])-int(normal[k]['level']) for k in base))
for k in base:
    before, after = int(normal[k]['walletP']),int(clean[k]['walletP'])
    if abs(after-before)*100 >= before:
        print(k,'wallet %',(after-before)*100/before)
for field in ('directP','support'):
    shares = [int(r[field])*100/int(r['walletP']) for r in normal.values()]
    print(field,'median relative to wallet %',median(shares),'under 1%',sum(x<1 for x in shares))
for k in base:
    if normal[k]['hidden']!='0' or normal[k]['levelUps']!='0':
        print('screen overlap',k,'hidden',normal[k]['hidden'],'levelUps',normal[k]['levelUps'])
