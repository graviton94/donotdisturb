"""Check branching at identical natural fever starts. Avoid counting impossible waits as losses."""
from collections import Counter, defaultdict
from pathlib import Path
import csv
import sys
from statistics import median

groups=defaultdict(dict)
sessions=set()
with open(sys.argv[1]) as f:
    for row in csv.DictReader(f):
        profile,deck,opening=(row.pop(k) for k in ('profile','deck','opening'))
        r={k:int(v) for k,v in row.items()}
        session=(profile,r['day'],deck,r['thinkMs'])
        sessions.add(session)
        if opening=='none':
            assert r['move']==-1 and not r['valid']
            continue
        key=session+(r['move'],opening,r['energy'])
        assert r['wait'] not in groups[key]
        groups[key][r['wait']]=r
        if r['valid']:
            assert r['feverMoves']>=1 and r['hits']<=r['feverMoves']
            assert 0<=r['paidBefore']<=r['wait'] and r['spent']>=r['paidBefore']
            assert r['moves']>=r['wait']+r['feverMoves']
            assert 0<=r['gaugeBp']<=10000 and r['endEnergy']>=0
assert len(sessions)==220 and groups
starts=Counter(k[:4] for k in groups)
with (Path(__file__).resolve().parents[2]/'docs/balance/decision-data/sessions.csv').open() as f:
    expected={(r['profile'],int(r['day']),r['deck'],int(r['thinkMs'])):int(r['starts'])
              for r in csv.DictReader(f) if r['mode']=='budget' and r['policy']=='assist'}
assert sessions==expected.keys() and all(starts[k]==v for k,v in expected.items())
for g in groups.values():
    assert set(g)=={0,1,2} and g[0]['valid'] and g[1]['valid']>=g[2]['valid']

def report(label,batch):
    for wait in (1,2):
        pairs=[(g[0],g[wait]) for g in batch if g[wait]['valid']]
        if not pairs:
            print(label,wait,0,len(batch))
            continue
        ratios=[b['direct']/a['direct'] for a,b in pairs if a['direct']>0]
        assert len(ratios)==len(pairs)
        delta=[b['endEnergy']-a['endEnergy'] for a,b in pairs]
        wins=sum(x>1.01 for x in ratios)
        losses=sum(x<.99 for x in ratios)
        print(label,wait,len(pairs),len(batch),round(median(ratios),4),wins,len(pairs)-wins-losses,losses,
              sum(b['paidBefore'] for _,b in pairs),sum(x<0 for x in delta),
              sum(x>1.01 and d>=0 for x,d in zip(ratios,delta)),round(sum(delta)/len(delta),2))
print('sessions',len(sessions),'ready',len(groups),'never',len(sessions-{k[:4] for k in groups}))
print('group wait valid ready pRatio wins even losses paidBefore fewerCells winsNoDeficit meanDelta')
report('all',list(groups.values()))
for index in (2,3,5):
    for value in sorted({k[index] for k in groups}):
        report(str(value),[g for k,g in groups.items() if k[index]==value])
