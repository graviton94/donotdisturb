"""Aggregate play-choice paired runs. Both base and renewal must use the same clock."""
import csv
import sys
from collections import Counter
from pathlib import Path
from statistics import mean, median


def records(path):
    with path.open() as src:
        return list(csv.DictReader(src))


def study(path):
    samples = records(path)
    totals = records(path.with_name(path.stem+"-goals.csv"))
    def total(key):
        return sum(float(r[key]) for r in samples)
    final = {r['seed']:int(r['cumulative_p']) for r in totals}
    result = [path.stem,len(final),len(samples),round(100*total('visible')/total('oracle'),2),
              round(100*total('visible')/total('max_p'),2),round(100*total('random')/total('oracle'),2),
              round(100*mean(int(r['oracle_chain'])>=3 for r in samples),2),sum(final.values())]
    moves_file = path.with_name(path.stem+"-moves.csv")
    if moves_file.exists():
        moves = records(moves_file)
        by_grade = Counter(r['grade'] for r in moves)
        result.extend([len(moves),*(by_grade[k] for k in ['perfect','great','good']),
                       median(int(r['combo']) for r in moves),sum(r['note']=='true' for r in moves)])
        for stage in ('forecast_hunt','spam_rush'):
            live = [r for r in moves if r['stage']==stage]
            result.extend([len(live),sum(int(r['bonus'])>0 for r in live)])
    return result


writer = csv.writer(sys.stdout,lineterminator='\n')
header = 'source,seeds,sampled,visibleHintPct,visibleBestPct,randomHintPct,hintChain3Pct,totalP,moves,perfect,great,good,medianCombo,notes,hunt,huntPaid,rush,rushPaid'.split(',')
writer.writerow(header)
for source in sys.argv[1:]:
    row = study(Path(source))
    writer.writerow(row+['']*(len(header)-len(row)))
