# C4 이정표 검토

기준 d2596c08. 마지막 앱은 졸업 기준에서 제외한다. 매일 60분 Best, 5유형 각 8시드, 84일이다. 날짜는 첫 플레이부터 경과한 일수다. 첫 공장 초기화·동기화와 티어 5·6은 실제 도달 시점, 리그는 초기화·동기화 직전과 하루 끝의 최고 성장 점수를 그날 종료 시 기록한다. 첫 리그(0점)는 1일로 센다. 이름이 있는 7개 리그의 문턱은 RankLeague.opens에서 읽는다. 빈칸은 미도달이며 중앙값·범위는 도달한 계정만 계산하고 분모를 함께 표시한다.

## 재현

저장소 루트에서 SIM_ 변수가 없는 셸과 새 출력 폴더를 쓴다. 중단 시 같은 코드와 인자로 다시 실행하면 완료 계정이 유지된다.

```sh
./gradlew -p tools/economy-sim installDist
export SIM_LIVE_RULES=1 SIM_SCREEN_ONLY=1 SIM_GROWTH_V1=1 SIM_MILESTONES=1
export JAVA_OPTS="-Xmx2800m -XX:+UseParallelGC -Djava.util.concurrent.ForkJoinPool.common.parallelism=6"
tools/economy-sim/build/install/economy-sim/bin/economy-sim launch-v1 out/milestones 84 8 all Best
python3 tools/economy-sim/milestones.py out/milestones docs/balance/late-growth-data/milestones.csv
```

기존 late-growth-gate.py와 같은 기준으로 첫 3회차를 제외한 최대 5자리, 21일 이후 최장 정체 14일을 확인한다. 기존 accounts-12-27-d9.csv의 첫 동기화와 같은 계정끼리 대조한다.

## 선택지 초안 (미적용)

Engine.canSync는 초기화 횟수·레벨과 최소 경과일을 모두 검사한다. 12일 하한만 낮춰도 유형별 차이가 보장되지는 않는다. 아래 일수는 **실측값이 아니라 비교할 목표**이며 공통으로 20일째 1장과 30일째 2장인 출석 ★강화권을 30일째 1장만 남기는 안이다. 다른 출석 보상은 유지한다.

| 안 | 첫 동기화 공통 하한 | 첫 동기화 목표(Free / Ads / Pass / Spend30 / Spend100) | 이점과 위험 |
|---|---|---|---|
| A | 11일 | 12 / 12 / 11 / 11 / 11 | 현재 리듬 보존. 결제 유형 간 차이가 작다. |
| B | 9일 | 12 / 11 / 10 / 9.5 / 9 | 성장 차이가 드러날 여유가 있다. 백업 상점을 다 사기 전에 넘어갈 수 있다. |
| C | 7일 | 12 / 11 / 10 / 8 / 7 | 큰 차이를 실험할 수 있다. 초반 학습·후반 점프 위험이 가장 크다. |

B부터 실험을 권한다. 유형별로 별도 잠금을 두지 않고 공통 규칙 변경만 실험한다. 40계정 재측정과 추가 목표 검토, JY 선택 전에는 적용하지 않는다.
