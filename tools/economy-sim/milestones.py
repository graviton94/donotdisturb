"""Join a fresh 84-day launch-v1 run to its league observations and late-growth checks."""
import csv
from pathlib import Path
import statistics
import subprocess
import sys

profiles = ['Free', 'Ads', 'Pass', 'Spend30', 'Spend100']
keys = [(p, str(i)) for p in profiles for i in range(1, 9)]


def read(path):
    with path.open(newline='') as src:
        rows = list(csv.DictReader(src))
    data = {(r['profile'], r['seed']): r for r in rows}
    if len(rows) != len(keys) or set(data) != set(keys):
        raise ValueError(f'{path}: expected exactly 5 profiles × 8 seeds')
    return data


def summarize(values):
    reached = sorted(float(x) for x in values if x != '')
    if not reached:
        return '0/8'
    med = statistics.median(reached)
    return f'{med:.2f} ({reached[0]:.2f}–{reached[-1]:.2f}, {len(reached)}/8)'


def main(root, output):
    seeds = read(root / 'seeds.csv')
    leagues = read(root / 'leagues.csv')
    subprocess.run([sys.executable, str(Path(__file__).with_name('late-growth-gate.py')),
                    str(root), '--csv', str(root / 'gate.csv')], check=True, stdout=subprocess.DEVNULL)
    gate = read(root / 'gate.csv')
    old = read(Path(__file__).resolve().parents[2] / 'docs/balance/late-growth-data/accounts-12-27-d9.csv')
    fields = ['reset_day', 'sync_day', 'tier5_day', 'tier6_day']
    thresholds = [x for x in leagues[keys[0]] if x.startswith('league_')]
    if len(thresholds) != 7:
        raise ValueError('Check RankLeague.opens against the seven named leagues')
    rows = []
    for k in keys:
        s, l, g = seeds[k], leagues[k], gate[k]
        if s['days'] != '84' or s['input'] != 'Best' or l['input'] != 'Best':
            raise ValueError(k)
        days = [float(l[x] or 'inf') for x in thresholds]
        if days[0] != 1 or days != sorted(days) or any(d > 84 and d != float('inf') for d in days):
            raise ValueError(k)
        rows.append({**{x: s[x] for x in ['profile','seed'] + fields},
                     **{x: l[x] for x in thresholds},
                     **{x: g[x] for x in ['largest_jump_digits','longest_wait_days','pass']},
                     'd9_sync': old[k]['first_sync_day']})
    with output.open('w', newline='') as dst:
        w = csv.DictWriter(dst, rows[0], lineterminator='\n')
        w.writeheader()
        w.writerows(rows)
    print('| 일수 | ' + ' | '.join(profiles) + ' |')
    print('|---|' + '---|' * len(profiles))
    for name in fields + thresholds + ['d9_sync']:
        print('| ' + name + ' | ' + ' | '.join(
            summarize([r[name] for r in rows if r['profile'] == p]) for p in profiles) + ' |')
    print('gate:', sum(r['pass'] == 'yes' for r in rows), '/40')
    if any(r['pass'] != 'yes' for r in rows):
        raise SystemExit(1)


if __name__ == '__main__':
    main(Path(sys.argv[1]), Path(sys.argv[2]))
