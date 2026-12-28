"""Run from docs/balance. Candidate contract examples only, no account or network."""
from pathlib import Path
import json,re,itertools,collections
x=json.loads(Path('x7-screen-example.json').read_text())
d=x['dungeons'][0]
assert d['dungeonId']=='p' and d['unlockLevel']==25 and 'minimumPerKind' not in d['eligibility']
assert set(d['deck']['selectedIds']) <= {a['id'] for a in d['deck']['eligibleApps']}
apps=re.findall(r'^\s*app\("[^"]+".*?Category\.(\w+), (\d+)',next(Path('../../core').rglob('Content.kt')).read_text().split('val starter =')[0],re.M)
for level in [24,25,40,60,79,80]:
 c=collections.Counter(k for k,v in apps if k!='Game' and int(v)<=level)
 assert len(c)==5
 print(level,sorted(c.values()),min(a+b for a,b in itertools.combinations(c.values(),2)))
for counts in itertools.product(range(6),repeat=5):
 for i,j in itertools.permutations(range(5),2):
  for best in [24,25,79,80]:
   slots=min(5,counts[i]+(counts[j] if best<80 else 0))
   assert (best>=25 and slots>0)==(best>=25 and (counts[i]>0 or (best<80 and counts[j]>0)))
def partial(r,b):return r*max(0,min(10000,b))//20000
for r in [1,2,8,15,10**45]:
 for bp in range(10001):
  assert 0<=partial(r,bp)<r
class Model:
 def __init__(self):
  self.week=1;self.rev=0;self.remaining=3;self.open=None;self.first=set();self.receipts={};self.paid=0
 def act(self,key,week,rev,op,sid,bp=0):
  body=week,rev,op,sid,bp
  if key in self.receipts:
   old,value=self.receipts[key]
   return value if body==old else 'conflict'
  if week!=self.week:return 'expired'
  if rev!=self.rev:return 'stale'
  if op=='start':
   if self.open or self.remaining<=0:return 'blocked'
   self.open=sid;self.remaining-=1;value='open'
  elif self.open!=sid:return 'closed'
  elif op in ('pause','resume'):value='open'
  else:
   first=op=='clear' and ('data',5) not in self.first
   amount=8 if op=='clear' else partial(8,bp)
   if first:self.first.add(('data',5))
   self.open=None;self.paid+=amount+(2 if first else 0)
   value=({'data':str(amount)} if amount else {},{'data':'2'} if first else {})
  self.rev+=1;self.receipts[key]=body,value
  return value
for op in ['fail','quit','clear']:
 m=Model()
 assert m.act('s',1,0,'start','a')==m.act('s',1,0,'start','a')=='open'
 assert m.act('b',1,0,'start','b')=='stale'
 assert m.act('s',1,0,'start','b')=='conflict'
 m.act('p',1,1,'pause','a');m.act('r',1,2,'resume','a')
 assert m.remaining==2
 v=m.act('end',1,3,op,'a',7500)
 assert v==m.act('end',1,3,op,'a',7500)
 assert m.paid==(10 if op=='clear' else 3)
 assert m.act('other',1,4,'clear','a')=='closed'
 m.act('s2',1,4,'start','c')
 assert bool(m.act('e2',1,5,'clear','c')[1])==(op!='clear')
 m.act('s3',1,6,'start','d');m.act('e3',1,7,'quit','d')
 assert m.act('s4',1,8,'start','e')=='blocked'
 m.week=2;m.remaining=3;m.open=None
 assert m.act('r2',1,8,'resume','d')=='expired'
 m.act('s5',2,8,'start','f')
 assert m.act('e5',2,9,'clear','f')[1]=={}
for a in json.loads(Path('x7-results.json').read_text()):
 r=a['result'];assert r['dungeonId']=='data'
 if not r['cleared']:
  amount=partial(8,r['ratioBp'])
  assert r['received']==({'data':str(amount)} if amount else {}) and r['first']=={}
print('OK')

cap=collections.Counter(k for k,v in apps if int(v)<=d['eligibility']['highestLevel'])
assert all(v<=cap[k] for k,v in d['eligibility']['baseCounts'].items())
assert Path('x7-screen-example.json').read_text() in Path('api-changes.md').read_text()
# Paused at rollover, then a late finish. The prior reservation cannot spend a new entry.
m=Model();m.act('s',1,0,'start','a');m.act('p',1,1,'pause','a')
m.week=2;m.remaining=3;m.open=None
assert m.act('late',1,2,'clear','a')=='expired'
assert m.act('late2',2,2,'clear','a')=='closed'
assert m.remaining==3 and m.paid==0
# Competing terminal requests with distinct keys against a single revision.
for winner,other in [('clear','quit'),('quit','clear')]:
 m=Model();m.act('s',1,0,'start','a');m.act('w',1,1,winner,'a',7500)
 assert m.act('l',1,1,other,'a',7500)=='stale'
 assert m.paid==(10 if winner=='clear' else 3)
print('rollover, race and fixture OK')
