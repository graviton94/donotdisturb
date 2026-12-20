"""Compare payout of paired two-move branches and independent policy runs."""
import csv
import sys
from statistics import median

with open(sys.argv[1]) as source:
    rows=list(csv.DictReader(source))
for k in ['p0','p250','p500','p750','p1000']:
    ratios=[int(r[k])/int(r['immediate']) for r in rows]
    print(k,sum(x>1 for x in ratios),sum(x==1 for x in ratios),sum(x<1 for x in ratios),round(median(ratios),3))
print('New wins',sum(int(r['p0'])<=int(r['immediate'])<int(r['p750']) for r in rows))
with open(sys.argv[2]) as source:
    data=list(csv.DictReader(source))
hint={r['seed']:int(r['earned']) for r in data if r['policy']=='hint'}
for policy in ('hint','always','selective','unmatched','matched'):
    group=[r for r in data if r['policy']==policy]
    assert len(group)==len(hint)==30
    print(policy,*[sum(int(r[k]) for r in group) for k in ('offers','attempts','completed','earned')],
          sum(int(r['earned'])>hint[r['seed']] for r in group))
