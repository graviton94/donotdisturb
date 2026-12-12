"""Collect paired live-engine runs. Usage: python3 star_report.py RUN_DIR REPORT_DIR"""
import csv
import json
import shutil
import sys
from pathlib import Path
from statistics import median

src, dest = map(Path, sys.argv[1:])
dest.mkdir(parents=True, exist_ok=True)
profiles = ['Free', 'Ads', 'Pass', 'Spend30', 'Spend100']
arms = ['base', 'Evolved', 'Sets', 'NoMega', 'RankSets', 'Focus', 'Spread']


def read(path):
    with path.open(encoding='utf8') as f:
        return list(csv.DictReader(f))


def write(name, rows):
    with (dest / name).open('w', newline='', encoding='utf8') as f:
        output = csv.DictWriter(f, fieldnames=rows[0].keys(), lineterminator='\n')
        output.writeheader()
        output.writerows(rows)


def collect(arm, profile, seed):
    stem = src / arm / f'{profile}-{seed}'
    log = read(stem.with_suffix('.daily.csv'))
    assert len(log) == 84 and int(log[-1]['day']) == 84
    d = log[-1]
    milestones = {r['milestone']: r['day'] for r in read(stem.with_suffix('.milestones.csv'))}
    sets = stem.with_suffix('.sets.csv')
    if arm != 'base':
        assert sets.exists()
    worn = {r['set']: int(r['equipped_swipes']) for r in read(sets)} if sets.exists() else {}
    return dict(arm=arm, profile=profile, seed=seed, **milestones,
                **{k: d[k] for k in ('peak', 'resets', 'syncs', 'cumulative_log10')},
                equipped=sum(worn.values()), full=sum(v for k, v in worn.items() if k.endswith('2')))


runs = [collect(a, p, s) for a in arms for p in profiles for s in range(1, 9)]
write('paired84.csv', runs)
overview, comparisons = [], []
for arm in arms:
    groups = [[r for r in runs if r['arm'] == arm and r['profile'] == p] for p in profiles]
    for p, group in zip(profiles, groups):
        summary = dict(arm=arm, profile=p)
        for metric in ('reset', 'tier5', 'tier6', 'sync', 'last_app', 'lv124', 'peak', 'cumulative_log10'):
            values = [float(r[metric]) for r in group if r[metric] != '']
            summary[metric + '_n'] = len(values)
            summary[metric + '_median_reached'] = round(median(values), 3) if values else ''
        summary['equipped_n'] = sum(r['equipped'] > 0 for r in group)
        summary['full_n'] = sum(r['full'] > 0 for r in group)
        overview.append(summary)
    for metric in ('tier5','tier6','sync','last_app','lv124','cumulative_log10'):
        counts = dict(better=0, tied=0, worse=0, upper_only=0, lower_only=0, neither=0)
        for lower, upper in zip(groups, groups[1:]):
            for left, right in zip(lower, upper):
                assert left['seed'] == right['seed']
                a, b = left[metric], right[metric]
                if not a or not b:
                    counts['lower_only' if a else 'upper_only' if b else 'neither'] += 1
                else:
                    delta = (float(b) - float(a)) * (1 if metric == 'cumulative_log10' else -1)
                    counts['better' if delta > 0 else 'worse' if delta < 0 else 'tied'] += 1
        assert sum(counts.values()) == 32
        comparisons.append(dict(arm=arm, metric=metric, **counts))
write('summary84.csv', overview)
write('adjacent84.csv', comparisons)

study = src / 'study'
for file in ('fixed.csv','curves.csv','census.csv'):
    shutil.copyfile(study / file, dest / file)
shutil.copytree(study / 'fixtures', dest / 'fixtures', dirs_exist_ok=True)
fixed = read(study / 'fixed.csv')
assert len(fixed) == 384
pairs = []
for deck in sorted({r['deck'] for r in fixed}):
    for minutes in ('15','60'):
        data = {(r['policy'],r['seed']): r for r in fixed if r['deck'] == deck and r['minutes'] == minutes}
        cases = [('Max','Zero')]
        if ('Focus','1') in data:
            cases += [('Single','Zero'),('Focus','Zero'),('Focus','Spread'),('Focus','NoSet')]
        for treatment, control in cases:
            x, y = [[data[k,str(i)] for i in range(1,9)] for k in (treatment, control)]
            ratios = [int(a['gross_p']) / int(b['gross_p']) for a,b in zip(x,y)]
            pairs.append(dict(deck=deck, minutes=minutes, treatment=treatment, control=control,
                              cost_a=x[0]['credits'], cost_b=y[0]['credits'], p_ratio=round(median(ratios),5),
                              wins=sum(q>1 for q in ratios), ties=sum(q==1 for q in ratios),
                              **{k:median(int(a[k])-int(b[k]) for a,b in zip(x,y))
                                 for k in ('fevers','gauge_bp','recovered','swipes','triples','set_hits')}))
write('fixed-pairs.csv', pairs)

effects = json.loads((Path(__file__).resolve().parents[2] / 'docs/content/app-effects.ko.json').read_text())
curves = read(study / 'curves.csv')
census = read(study / 'census.csv')
assert len(census) == 68 and len(curves) == 408
audit = []
for row in census:
    app = row['app']
    steps = [r for r in curves if r['app'] == app]
    assert [r['stars'] for r in steps] == list('012345')
    text = effects[app]
    audit.append(dict(app=app, trigger=text['when'], legacy_effect=text['then'],
                      **{k:steps[0][k] for k in ('tier','level','resets','kind')},
                      **{'star'+s['stars']:s['value'] for s in steps},
                      cost=steps[-1]['total_data'], state_pct=100*int(row['changed_inputs'])/int(row['inputs']),
                      unseen_steps='|'.join(str(i) for i in range(1,6) if not int(row[f'changed_at_{i}'])),
                      **{k:row[k] for k in ('delta_p','delta_bp','delta_cells','board_changes')}))
write('audit.csv', audit)
