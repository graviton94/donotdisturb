"""Keep the largest direct payout and its predecessor for the four outlier windows."""
import csv
import sys
from collections import defaultdict

traces=defaultdict(list)
with open(sys.argv[1]) as source:
    for row in csv.reader(source):
        assert len(row)==13
        traces[tuple(row[:3])].append(row)
writer=csv.writer(sys.stdout,lineterminator='\n')
writer.writerow('profile,day,reach,move,planPermille,kind,event,app,burstApps,directP,walletP,megaP,sources'.split(','))
for key, rows in sorted(traces.items()):
    peak=max(range(len(rows)),key=lambda i:int(rows[i][9]))
    writer.writerows(rows[max(0,peak-1):peak+1])
