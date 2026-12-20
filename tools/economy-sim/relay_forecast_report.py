"""Compare nested plan reach on the same 120 moves, not different player economies."""
import csv
import sys
from collections import Counter
from statistics import median


def report(rows):
    sessions = [x for x in rows if x['slot'] == '0']
    key = lambda x: (x['profile'], x['seed'], x['day'])
    assert sessions and len({key(x) for x in sessions}) == len(sessions)
    for depth in range(2, 6):
        proposals = [x for x in rows if 2 <= int(x['slot']) <= depth]
        counts = Counter(map(key, proposals))
        done = [x for x in proposals if x['done'] == 'true']
        wins = sum(int(x['planP']) > int(x['hintP']) for x in done)
        ties = sum(int(x['planP']) == int(x['hintP']) for x in done)
        print(depth, len(sessions), len(proposals), len(counts), median(counts[key(x)] for x in sessions),
              len(done), wins, ties, sum(int(x['steps']) > 0 for x in done),
              sum(int(x['planMs']) > int(x['hintMs']) for x in done))


with open(sys.argv[1]) as f:
    samples = list(csv.DictReader(f))
print('reach sessions opportunities sessions_with median completed wins ties goal_extra slower')
levels = {(r['profile'], r['seed'], r['day']):int(r['level']) for r in samples if r['slot']=='0'}
def late(r):
    return levels[r['profile'],r['seed'],r['day']] >= 100
for label, group in [('all', samples), ('endLv<100', [s for s in samples if not late(s)]),
                     ('endLv>=100', [s for s in samples if late(s)])]:
    print(label)
    report(group)

if len(sys.argv)>2:
    with open(sys.argv[2]) as f:
        windows=list(csv.DictReader(f))
    for deck in ['original','small']:
        subset=[x for x in windows if x['deck']==deck]
        base={(x['profile'],x['day']):int(x['directP']) for x in subset if x['reach']=='0'}
        wallet={(x['profile'],x['day']):int(x['walletP']) for x in subset if x['reach']=='0'}
        assert len(base)==len(wallet)==40
        print(deck,'reach attempted won windows_with_win faster_income equal median_pct wallet_within_1pct wallet_median_pct')
        for n in ('0','2','3','4','5'):
            group=[x for x in subset if x['reach']==n]
            assert len(group)==40
            ratios=[int(r['directP'])/base[r['profile'],r['day']] for r in group]
            changes=[100*(int(r['walletP'])-wallet[r['profile'],r['day']])/wallet[r['profile'],r['day']] for r in group]
            print(n,sum(int(r['tries']) for r in group),sum(int(r['won']) for r in group),
                  sum(int(r['won'])>0 for r in group),sum(r>1 for r in ratios),
                  sum(r==1 for r in ratios),round(100*(median(ratios)-1),2),sum(abs(x)<1 for x in changes),median(changes))
