"""Export matched daily checkpoints from launch-v1 directories (see day-pacing.md)."""
import csv
from pathlib import Path
from statistics import median
import sys

root, out = map(Path, sys.argv[1:3])
profiles = ['Free','Pass','Spend100']
with out.open('w',newline='') as dst:
    writer = csv.writer(dst,lineterminator='\n')
    writer.writerow('case,profile,seed,day,highest_observed,end_level,moves,wallet_P,to_next_P,max_active_minutes,first_reset_day'.split(','))
    for name in sys.argv[3:]:
        path = root/name
        with (path/'seeds.csv').open() as file:
            resets = {(r['profile'],r['seed']):int(float(r['reset_day']))+1 if r['reset_day'] else ''
                      for r in csv.DictReader(file) if r['input']=='Best'}
        groups = {}
        seen = {}
        with (path/'pacing.csv').open() as file:
            for r in csv.DictReader(file):
                p,seed,d = r['profile'],r['seed'],int(r['day'])
                if p not in profiles or r['input']!='Best':
                    continue
                key = p,seed
                peak = seen[key] = max(seen.get(key,0),int(r['peak']),int(r['level']))
                if d<=7 or d==10 or d%7==0:
                    writer.writerow([name,p,seed,d,peak,r['level'],r['moves'],r['wallet'],r['left'],
                                     round(float(r['plateau']),2),resets[key]])
                    groups.setdefault((d,p),[]).append(peak)
        def summary(values):
            return f'{median(values):g} ({min(values)}–{max(values)})'
        print(f'\n### {name}\n\n| 일 | 무과금 | 패스 | 월 10만 |\n|---|---|---|---|')
        for day in sorted({d for d,p in groups}):
            print('|',day,'|',' | '.join(summary(groups[day,p]) for p in profiles),'|')
        print('| 첫 초기화 |',' | '.join(summary([v for (p,i),v in resets.items() if p==prof and v])
                  for prof in profiles),'|')
