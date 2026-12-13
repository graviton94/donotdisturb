"""Validate the voucher ledger and collect paired progression trials."""
import csv
import sys
from pathlib import Path
from statistics import median

root, dest = map(Path,sys.argv[1:])
dest.mkdir(parents=True,exist_ok=True)
profiles = ['Free','Ads','Pass','Spend30','Spend100']


def read(file):
    with file.open() as stream:
        return list(csv.DictReader(stream))


def write(name, rows):
    with (dest / name).open('w',newline='') as stream:
        writer = csv.DictWriter(stream,fieldnames=rows[0],lineterminator='\n')
        writer.writeheader()
        writer.writerows(rows)


def collect(arm, profile, seed):
    prefix = root / arm / f'{profile}-{seed}'
    daily = read(prefix.with_suffix('.daily.csv'))
    assert len(daily) == 84 and int(daily[-1]['day']) == 84
    days = {r['milestone']: r['day'] for r in read(prefix.with_suffix('.milestones.csv'))}
    row, = read(prefix.with_suffix('.path.csv'))
    assert int(row['issued']) == int(row['spent']) + int(row['left']) == 40
    assert 0 <= int(row['all_owned_cap']) <= int(row['all_active_cap']) <= int(row['any_active_cap']) <= int(row['checks'])
    assert (row['profile'],int(row['seed'])) == (profile,seed)
    stars = {a['app']:int(a['stars']) for a in read(prefix.with_suffix('.stars.csv'))}
    assert max(stars.values(),default=0) <= 5
    assert bool(row['first_five']) == (5 in stars.values())
    sets = read(prefix.with_suffix('.sets.csv'))
    row.setdefault('target_rank','0')
    row.setdefault('target_spend','0')
    return dict(arm=arm,**row,**days,peak=daily[-1]['peak'],log10=daily[-1]['cumulative_log10'],
                equipped=sum(int(r['equipped_swipes']) for r in sets),monster=stars.get('game_monster',0))


paths = []
summary = []
for arm, seeds in [('run',8),('ten',1),('plus',8),('target',2)]:
    for p in profiles:
        rows = [collect(arm,p,i+1) for i in range(seeds)]
        paths.extend(rows)
        s = dict(arm=arm,profile=p,seeds=seeds)
        for key in ('first_use','spent','left','steps','data_spent','first_five','mutation_ready','reset',
                    'tier5','tier6','sync','last_app','peak','log10','monster'):
            values = [float(r[key]) for r in rows if r[key]!='']
            s[key+'_n'] = len(values)
            s[key+'_median_reached'] = round(median(values),5) if values else ''
        for key in ('checks','any_active_cap','all_active_cap','all_owned_cap'):
            s[key] = sum(int(r[key]) for r in rows)
        s['equipped_n'] = sum(bool(r['equipped']) for r in rows)
        summary.append(s)
write('runs.csv',paths)
write('profiles.csv',summary)

paired = []
for arm in ('run','plus'):
    for key in ('tier5','tier6','last_app','log10'):
        counts = dict(better=0,tie=0,worse=0,upper_only=0,lower_only=0,neither=0)
        data = {(r['profile'], r['seed']):r[key] for r in paths if r['arm']==arm}
        for p,q in zip(profiles,profiles[1:]):
            for i in range(1,9):
                a,b = data[p,str(i)],data[q,str(i)]
                if not a or not b:
                    counts['lower_only' if a else 'upper_only' if b else 'neither'] += 1
                else:
                    change = (float(b)-float(a))*(1 if key=='log10' else -1)
                    counts['better' if change>0 else 'worse' if change<0 else 'tie'] += 1
        assert sum(counts.values()) == 32
        paired.append(dict(arm=arm,metric=key,**counts))
write('adjacent.csv',paired)

fixed = read(root / 'fixed/vouchers.csv')
assert len(fixed) == 384
baseline = {(r['anchor'],r['seed'],r['minutes']):r for r in fixed if r['policy']=='save'}
assert len(baseline)==96
for r in fixed:
    other = baseline[r['anchor'],r['seed'],r['minutes']]
    assert other['deck'] == r['deck']
    assert int(r['left']) == (10 if r['policy']=='save' else 0)
    r['delta_pct'] = round(100*(int(r['gross_p'])-int(other['gross_p']))/int(other['gross_p']),10)
    r['extra_swipes'] = int(r['swipes'])-int(other['swipes'])
    r['extra_fevers'] = int(r['fevers'])-int(other['fevers'])
write('fixed.csv',fixed)
stats = []
for minutes in ('15','60'):
    for policy in ('wide','pair','single'):
        for anchor in ['all'] + sorted({r['anchor'] for r in fixed}):
            rows = [r for r in fixed if r['minutes']==minutes and r['policy']==policy
                    and anchor in ('all',r['anchor'])]
            gains = [r['delta_pct'] for r in rows]
            stats.append(dict(minutes=minutes,policy=policy,anchor=anchor,n=len(rows),
                         median_pct=round(median(gains),7),positive=sum(x>0 for x in gains),
                         gain_ge_1_pct=sum(x>=1 for x in gains),loss_le_minus_1_pct=sum(x<=-1 for x in gains),
                         extra_swipes=median(r['extra_swipes'] for r in rows),
                         extra_fevers=median(r['extra_fevers'] for r in rows)))
write('fixed-summary.csv',stats)

protected = read(root / 'protect/vouchers.csv')
assert len(protected) == len(fixed)
probes = []
for base, new in zip(fixed, protected):
    assert all(base[k] == new[k] for k in ('anchor','seed','policy','minutes','deck','left'))
    if base['policy'] != 'single' or base['anchor'] not in ('search','ai','green'):
        assert all(base[k] == v for k,v in new.items())
        continue
    hold = baseline[base['anchor'],base['seed'],base['minutes']]
    probes.append(dict(**new,old_gauge=base['gauge_bp'],old_first=base['first_fever_swipe'],
                       old_fevers=base['fevers'],old_p=base['gross_p'],
                       delta_pct=round(100*(int(new['gross_p'])-int(hold['gross_p']))/int(hold['gross_p']),8)))
assert len(probes)==48
write('protected.csv', probes)
