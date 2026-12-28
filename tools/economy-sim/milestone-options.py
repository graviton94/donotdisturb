"""Compare three short, isolated SIM_RULES trials, with no changes to the game's rules."""
import csv
from pathlib import Path
import sys

from milestones import keys, profiles, read, summarize


def compare(parent, output):
    data = []
    for option, minimum in zip("ABC", [11, 9, 7]):
        folder = parent / f'dnd-opt-{minimum}'
        params = (folder / 'parameters.txt').read_text()
        if f';rules=v3FirstSyncMinDays={minimum};' not in params or 'milestones=1;' not in params:
            raise ValueError(f'Unexpected run parameters in {folder}')
        seeds, leagues = read(folder / 'seeds.csv'), read(folder / 'leagues.csv')
        fields = ['reset_day', 'sync_day', 'tier5_day', 'tier6_day']
        thresholds = [name for name in leagues[keys[0]] if name.startswith('league_')]
        print(f'### {option} · {minimum}일')
        print()
        print('| 일수 | ' + ' | '.join(profiles) + ' |')
        print('|---|' + '---|' * len(profiles))
        current = []
        for key in keys:
            s, l = seeds[key], leagues[key]
            if (s['days'], s['input'], l['input']) != ('14', 'Best', 'Best'):
                raise ValueError(key)
            current.append({'option': option, 'min_days': minimum,
                            **{x: s[x] for x in ['profile', 'seed'] + fields},
                            **{x: l[x] for x in thresholds}})
        for field in fields + thresholds:
            print('| ' + field + ' | ' + ' | '.join(
                summarize([r[field] for r in current if r['profile'] == p]) for p in profiles) + ' |')
        print()
        data.extend(current)
    with output.open('w', newline='') as dst:
        writer = csv.DictWriter(dst, data[0], lineterminator='\n')
        writer.writeheader()
        writer.writerows(data)


if __name__ == '__main__':
    compare(Path(sys.argv[1]), Path(sys.argv[2]))
