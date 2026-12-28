"""Combine archived Lv22 seed 1 and the launch-v1 seed 2..8 checkpoints."""
from pathlib import Path
import csv, statistics, sys
def read(p):
    with p.open() as f:
        return list(csv.DictReader(f))
base=Path('docs/balance/late-growth-data')
rows=[]
for r in read(base/'x11-levels.csv'):
    if (r['gate'],r['base'],r['every'])==('22','19','0'):
        rows.append([r['pace'],r['profile'],1,r['first'],r['resets'],r['syncs'],r['longest_wait_days'],r['largest_jump_digits'],r['pass'],r['last_app_day'],'90cca3a8'])
for pace in ['short','normal','long']:
    folder=Path(sys.argv[1])/('x11-'+pace)
    seeds={(s['profile'],s['seed']):s for s in read(folder/'seeds.csv')}
    for r in read(folder/'gate.csv'):
        s=seeds[r['profile'],r['seed']]
        rows.append([pace,r['profile'],int(r['seed']),int(float(s['reset_day']))+1,r['resets'],r['syncs'],r['longest_wait_days'],r['largest_jump_digits'],r['pass'],s['last_app_day'],'launch-v1'])
assert len(set(tuple(r[:3]) for r in rows))==len(rows)==72
with (base/'x11-8.csv').open('w') as out:
    w=csv.writer(out,lineterminator='\n')
    w.writerow('pace profile seed firstD resets syncs waitDays jump pass lastAppElapsed source'.split())
    w.writerows(sorted(rows))
for k in sorted(set(tuple(r[:2]) for r in rows)):
    a=[r for r in rows if tuple(r[:2])==k]
    def span(i):
        v=[int(r[i]) for r in a]
        return f'{min(v)}–{max(v)}'
    print(*k,statistics.median(int(r[3]) for r in a),span(4),span(5),max(float(r[6]) for r in a),max(float(r[7]) for r in a),sum(r[8]=='yes' for r in a))
