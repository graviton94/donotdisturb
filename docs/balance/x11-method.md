# X11 재현 노트

83fe4553만 임시 디렉터리에 풀어 실행했다. 아래 예는 원본 작업 트리에서 실행하지 않는다. 개발 브랜치나 운영 빌드의 소스를 변경할 필요가 없다. JDK 21, Gradle 8.13, Python 3을 썼다. 산식 실험은 backupLog 분모만 이동한다. resetLevel 전체를 바꾸면 동기화 자격·성장 보정까지 달라진다. OPEN은 Daily.kt의 세션 종료 시 초기화 결정에만 적용한다. 첫 회는 계정 누적 resetDays가 비었을 때이며 동기화 직후 첫 회가 아니다. 제시량은 티켓 사용 직전이다.

1. 별도 빈 디렉터리에 git archive 83fe4553으로 core/src/main과 tools/economy-sim을 추출한다. tools/economy-sim/late-growth-gate.py를 gate.py로 복사하고 docs/balance/late-growth-data를 만든다.
2. 아래 첫 블록을 probe.py로 저장하고 한 번 실행한 뒤 gradle -p tools/economy-sim installDist로 로컬 시뮬레이터만 컴파일한다.
3. 다음 두 블록은 각각 run.py와 summarize.py다. 순서대로 한 번씩 실행한다. 동일 환경변수 외의 SIM 설정은 두지 않는다. 한 계정의 낮은 문턱에서 실제로 초기화한 모든 시점이 새 조건도 만족하면 최초 분기 차이가 없으므로 참조를 쓴다. 다른 산식·계정·시간형 간 재사용은 없다. gate.py 원판 결과와 매일 누적 횟수가 일치하는지 검사한다. D9 최대 점프와 정체는 표시 반올림 전 판정한다. 매일 최고 레벨은 누적 최고, level은 일 종료 시점이다. league 열은 도달한 D 번호, sync_day·lv124_day·last_app_day는 경과일이며 빈칸은 미도달이다.

## probe.py

```python
from pathlib import Path
def patch(f,a,b):
 p=next(Path('.').rglob(f)); s=p.read_text();assert s.count(a)==1,(f,a);p.write_text(s.replace(a,b))
p=next(p for p in Path("core").rglob("*.kt") if "fun backupFilesExact(run" in p.read_text())
patch(p.name,'log10(levelP(resetLevel))','log10(levelP(System.getenv("FILE_BASE").toInt()))')
patch('Daily.kt','if (resets && s.level >= engine.rules.resetLevel && offer > 0 && resetChoice &&','if (resets && s.level >= engine.rules.resetLevel && offer > 0 && resetChoice && (s.level >= System.getenv("OPEN").toInt() || (tl.resetDays.isNotEmpty() && System.getenv("EVERY")=="0")) &&')
patch('Daily.kt','tl.lastResetLevel = s.level','java.io.File(System.getenv("PROBE"),payer.name+".log").appendText(listOf(day+1,session+1,s.level,offer,tl.resetDays.size).joinToString(",")+"\\n")\n                tl.lastResetLevel = s.level')
patch('Daily.kt','s.account.starVouchers, tl.resetDays.size).joinToString','s.account.starVouchers, tl.resetDays.size, tl.syncDays.size).joinToString')
patch('LaunchV1.kt','tenMoves,units,resets"','tenMoves,units,resets,syncs"')
```

## run.py

```python
import os,subprocess,concurrent.futures as cf,pathlib as pl
def run(p):
 for anchor in [19,22,21,23]:
  cache={a:[] for a in ['Free','Pass','Spend100']}
  for lv in ([21,22,23] if anchor==19 else [anchor]):
   for every in [0,1]:
    target=pl.Path('out',p,str(anchor)+'-'+str(lv)+'-'+str(every));target.mkdir(parents=True,exist_ok=True)
    need=[]
    for a in cache:
     for src,l,e,levels in cache[a]:
      if l<=lv and e<=every and levels[0]>=lv and (not every or min(levels)>=lv):
       (target/(a+'.ref')).write_text(str(src));break
     else:need.append(a)
    if not need:continue
    print(target,need,flush=True)
    env=dict(os.environ,SIM_LIVE_RULES='1',SIM_SCREEN_ONLY='1',SIM_GROWTH_V1='1',SIM_MILESTONES='1',SIM_PACE=p,OPEN=str(lv),FILE_BASE=str(anchor),EVERY=str(every),PROBE=str(target),JAVA_OPTS='-Xmx1800m -XX:ActiveProcessorCount=3 -XX:+UseParallelGC -Djava.util.concurrent.ForkJoinPool.common.parallelism=2')
    with open(target/'log','w') as f:subprocess.run(['tools/economy-sim/build/install/economy-sim/bin/economy-sim','launch-v1',str(target/'raw'),'84','1',','.join(need),'Best'],env=env,stdout=f,stderr=f,check=True)
    for a in need:
     levels=[int(s.split(',')[2]) for s in (target/(a+'.log')).read_text().splitlines()]
     cache[a].append((target,lv,every,levels))
with cf.ThreadPoolExecutor(3) as pool:list(pool.map(run,['short','normal','long']))
```

## summarize.py

```python
import csv, subprocess, pathlib, sys
P=pathlib.Path
out=P('docs/balance/late-growth-data')
summary=[]; daily=[]; done=set()
for pace in ['short','normal','long']:
 for gate in [21,22,23]:
  for base in (19,gate):
   for every in [0,1]:
    for profile in ['Free','Pass','Spend100']:
     target=P('out',pace,f'{base}-{gate}-{every}')
     ref=target/(profile+'.ref')
     src=P(ref.read_text()) if ref.exists() else target
     folder=src/'raw'
     if not (folder/'leagues.csv').exists():continue
     if src not in done:
      subprocess.run(['python3','gate.py',str(folder),'--csv',str(src/'gate.csv')],stdout=subprocess.DEVNULL,check=True)
      done.add(src)
     def rows(name):
      return [r for r in csv.DictReader(open(folder/name)) if r['profile']==profile]
     obs=rows('pacing.csv');assert len(obs)==84
     z=rows('../gate.csv')[0];s=rows('seeds.csv')[0];lg=rows('leagues.csv')[0]
     log=list(csv.reader(open(src/(profile+'.log'))))
     assert int(log[0][2])>=gate and (not every or min(int(r[2]) for r in log)>=gate)
     assert obs[-1]['resets']==z['resets'] and obs[-1]['syncs']==z['syncs'],(src,profile,z,obs[-1])
     k=dict(pace=pace,profile=profile,gate=gate,base=base,every=every)
     peak=0
     for row in obs:
      row['observed']=row['peak']
      peak=max([peak,int(row['peak']),int(row['level'])]+[int(l[2]) for l in log if l[0]==row['day']])
      row['peak']=str(peak)
     for row in obs:daily.append(dict(**k,**{f:row[f] for f in ('day','peak','observed','level','resets','syncs')}))
     m=dict(**k,source=src.name,first=log[0][0],session=log[0][1],firstLv=log[0][2],offer=log[0][3],minLv=min(int(r[2]) for r in log))
     m.update({'D'+str(i):obs[i-1]['peak'] for i in [1,2,3,4,5,6,7,9,10,14,28,56,84]})
     m.update({'open'+str(l):next((r['day'] for r in obs if int(r['peak'])>=l),'') for l in (25,40,60,80)})
     m.update({i:z[i] for i in ['resets','syncs','longest_wait_days','largest_jump_digits','pass']})
     m['max_active_minutes']=round(float(obs[-1]['plateau']),2)
     m.update({i:s[i] for i in ['sync_day','lv124_day','last_app_day']})
     m.update({i:v for i,v in lg.items() if i.startswith('league_')})
     summary.append(m)
print(len(summary),'unique',sum(r['source']==f"{r['base']}-{r['gate']}-{r['every']}" for r in summary))
for data,name in [(summary,'levels'),(daily,'days')]:
 with open(out/('x11-'+name+'.csv'),'w') as f:
  w=csv.DictWriter(f,data[0],lineterminator='\n');w.writeheader();w.writerows(data)
```
