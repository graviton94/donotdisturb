"""Compare C4 first-passage times without dropping censored accounts."""
import csv
import sys
from pathlib import Path
from statistics import median

base = Path(__file__).resolve().parents[2]/'docs/balance/late-growth-data'
profiles = ['Free','Ads','Pass','Spend30','Spend100']
keys = {(p,str(i)) for p in profiles for i in range(1,9)}
targets = ['reset_day','tier5_day','tier6_day','sync_day','league_4500','league_5500',
           'league_7500','league_11000','league_17000','league_21500']

def read(path):
    with path.open() as src:
        return list(csv.DictReader(src))

def passed(row, field, days):
    value = row[field]
    if not value:
        return False
    return float(value) <= days if field.startswith('league') else float(value) < days

old = read(base/'milestone-options.csv')
for case in sys.argv[1:]:
    rows = read(base/(case+'.csv'))
    by_key = {(r['profile'],r['seed']):r for r in rows}
    assert len(rows)==40 and by_key.keys()==keys
    if case in ('C','B'):
        earlier = [r for r in old if r['option']==case]
        assert len(earlier)==40
        delta = [(r['profile'],r['seed'],field) for r in earlier for field in targets
                 if r[field] != (by_key[r['profile'],r['seed']][field]
                   if passed(by_key[r['profile'],r['seed']],field,14) else '')]
        print(f'\n{case} 이전 14일 기록과 일치하지 않은 항목 {len(delta)}/400.')
        if delta:
            print(delta[:10])
    print(f'\n### {case}\n')
    print('D9 통과',sum(r['pass']=='yes' for r in rows),'/40, 최대 점프',
          max(float(r['largest_jump_digits']) for r in rows),'자리, 최장 정체',
          max(float(r['longest_wait_days']) for r in rows),'일.\n')
    print('|항목|무과금|광고|패스|월 3만|월 10만|\n|---|---|---|---|---|---|')
    for field in targets:
        cells = []
        for profile in profiles:
            pool = [r for r in rows if r['profile']==profile]
            values = [float(r[field]) for r in pool if passed(r,field,84)]
            counts = '/'.join(str(sum(passed(r,field,d) for r in pool)) for d in [14,28,84])
            desc = f'{median(values):.2f} ({min(values):.2f}–{max(values):.2f})' if values else '미도달'
            cells.append(f'{counts} · {desc}')
        print('|',field,'|',' | '.join(cells),'|')
