"""Reproduce the decision tables and guard the historical hint baseline."""
import csv
from pathlib import Path
from statistics import median
import sys

root = Path(__file__).resolve().parents[2] / 'docs/balance'
data = Path(sys.argv[1]) if len(sys.argv)>1 else root / 'decision-data'

def read(path):
    with path.open() as stream:
        return list(csv.DictReader(stream))

def key(r):
    return r['profile'],r['day'],r['deck']

reference = {key(r): r for r in read(root/'skill-play-data/second.csv')
             if r['mode']=='clock' and r['policy']=='hint'}
assert len(reference)==110
for name in ('link','reserve'):
    rows=read(data/(name+'.csv'))
    assert len(rows)==110 and {key(r) for r in rows}==reference.keys()
    for r in rows:
        assert all(r[k]==reference[key(r)][k] for k in ('moves','direct'))
        assert int(r['wins'])+int(r['losses'])<=int(r['comparable'])<=int(r['accepts'])<=int(r['alt'])<=int(r['links'])<=int(r['moves'])
        assert int(r['both'])<=int(r['comparable'])
    for deck in ('early','original','small'):
        group=[r for r in rows if r['deck']==deck]
        totals={k:sum(int(r[k]) for r in group) for k in list(rows[0])[3:-1]}
        print(name,deck,'no alternative sessions',sum(r['different']=='0' for r in group),totals)

rows=read(data/'sessions.csv')
assert len(rows)==880
for r in rows:
    assert 0<=int(r['added'])<=int(r['starts'])*5000 and int(r['direct'])>0
    if r['mode']=='budget':
        assert 0<=int(r['paused'])<=int(r['starts'])*4000
    if r['mode']=='skill':
        assert r['paused']=='0'
for delay in ('1200','6000'):
    for deck in ('early','original','small'):
        def group(mode,policy='assist'):
            g={key(r):r for r in rows if r['deck']==deck and r['thinkMs']==delay
               and r['mode']==mode and r['policy']==policy}
            assert g.keys()=={k for k in reference if k[2]==deck}
            return g
        def ratio(a,b):
            return round(median(int(r['direct'])/int(b[k]['direct']) for k,r in a.items()),3)
        def fever(g):
            n=sum(int(r['starts']) for r in g.values())
            return round(sum(int(r['feverMoves']) for r in g.values())/n,2) if n else None
        old=group('clock','tutorial')
        assist,budget,skill=[group(m) for m in ('clock','budget','skill')]
        def triples(g):
            return round(100*sum(int(r['triples']) for r in g.values())/sum(int(r['moves']) for r in g.values()),1)
        assert all(r['misses']=='0' for r in assist.values())
        print(delay,deck,'triple %',triples(old),triples(assist),'assist/old',ratio(assist,old),'worse',sum(int(r['direct'])<int(old[k]['direct']) for k,r in assist.items()),
              'clock/skill',ratio(assist,skill),'budget/skill',ratio(budget,skill),
              'moves per fever: skill,budget,clock',fever(skill),fever(budget),fever(assist))
