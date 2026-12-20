"""First affordable swipe for fixed session-start goals, compared only on matching targets."""
import csv
import sys
from collections import Counter
from pathlib import Path

root = Path(__file__).resolve().parents[2]/'docs/balance/relay-forecast-data'
fields = 'profile day deck reach session moves won walletP app appCount appHit rank rankCount rankHit'.split()


def key(row):
    return tuple(row[k] for k in fields[:5])


with open(root/'wallet-sources.csv') as src:
    baseline = {key(r): r for r in csv.DictReader(src)}
with open(sys.argv[1]) as src:
    rows = list(csv.DictReader(src, fields))
lookup = {key(r): r for r in rows}
assert len(rows) == len(lookup) == 320 and lookup.keys() == baseline.keys()
for k, r in lookup.items():
    assert all(r[f] == baseline[k][f] for f in ('moves', 'won', 'walletP'))
    for goal in ('app', 'rank'):
        hit = int(r[goal+'Hit'])
        assert hit == -1 or 1 <= hit <= int(r['moves'])
        assert r[goal] != '-' or hit == -1

for session in ('1','2'):
    for goal in ('app','rank'):
        stats = Counter()
        pairs = Counter()
        for (profile,day,deck,reach,s), r in lookup.items():
            if s != session:
                continue
            h = int(r[goal+'Hit'])
            stats['absent' if r[goal]=='-' else 'miss' if h<0 else 'first' if h==1 else 'later'] += 1
            if reach != '0':
                continue
            other = lookup[profile,day,deck,'5',s]
            j = int(other[goal+'Hit'])
            if any(r[f] != other[f] for f in (goal,goal+'Count')):
                pairs['different'] += 1
            elif r[goal]=='-':
                pairs['absent'] += 1
            elif min(h,j)<0:
                pairs['neither' if h==j else 'hint only' if j<0 else 'plan only'] += 1
            else:
                pairs['faster' if j<h else 'slower' if j>h else 'equal'] += 1
        print(session, goal, stats, pairs)
with open(sys.argv[2],'w') as out:
    dst = csv.DictWriter(out,fields,lineterminator='\n')
    dst.writeheader()
    dst.writerows(sorted(rows,key=key))
