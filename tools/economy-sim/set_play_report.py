"""Run on set-play windows.csv to regenerate the adjacent summary."""
import csv
import sys
from collections import defaultdict
from pathlib import Path
from statistics import median

path = Path(sys.argv[1])
groups = defaultdict(list)
with path.open() as src:
    for row in csv.DictReader(src):
        groups[row['set'],row['tier'],row['policy']].append(row)
with path.with_name('summary.csv').open('w') as output:
    writer = csv.writer(output, lineterminator='\n')
    writer.writerow('set,tier,policy,n,triggered,total,medianExtraMoves,medianExtraFeverMoves,medianPct,up5,down5'.split(','))
    for key, rows in sorted(groups.items()):
        metric = dict(firewall='cells',relay='steps',cascade='follows',ignition='starts')[key[0]]
        counts = [int(r[metric]) for r in rows]
        diffs = [(int(r['p'])-int(r['oldP']))*100/int(r['oldP']) for r in rows]
        def delta(a,b):
            return median(int(r[a])-int(r[b]) for r in rows)
        writer.writerow([*key,len(rows),sum(n>0 for n in counts),sum(counts),delta('moves','oldMoves'),
                         delta('fever','oldFever'),round(median(diffs),3),
                         sum(n>=5 for n in diffs),sum(n<=-5 for n in diffs)])
