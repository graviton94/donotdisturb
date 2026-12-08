# 후기 앱 해금과 수집 이후 성장

기준 브랜치는 `ccr-balance-port`, 출발 커밋은 `287bdbd`다. [docs/balance/late-chain-goals.md §1–4](late-chain-goals.md)의 레벨마다 24회 목표와 [docs/balance/pass-choice-audit.md §1–3](pass-choice-audit.md)의 패스 비교를 이어받았다.

## 1. 코어 변경

**앱 해금 전.** 동기화 이후 Lv90 이상에서 이전 최고 레벨에 다시 닿았으면 다음 잠긴 앱의 레벨을 목표로 잡는다. 3폭발 이상을 직접 만든 스와이프를 한 번에 1회 센다. 8·16·24회가 되면 목표까지의 레벨 범위를 삼등분한 단계까지 부족한 P를 준다. 단계 레벨은 올림으로 정한다. 일반 수입으로 단계에 이미 닿았으면 그 단계에 지급할 P는 0이다. 중간에 일반 수입으로 레벨이 올라도 같은 앱의 목표 횟수는 이어진다. 앱이 먼저 열리면 기존 목표를 종료한다.

**마지막 앱 구매 후.** 처음으로 마지막 앱을 구매한 계정은 Lv124부터 같은 물리 연쇄를 만들 때마다 수입을 얻는다. 목표 카운터를 다시 채우거나 받기 버튼을 누르는 단계는 없다. 오래된 앱의 강화에도 역할이 있도록 이번에 터진 앱 중 가장 높은 실제 강화 랭크를 쓴다. 레벨 구간 폭을 `D`, 터진 앱의 최대 강화 랭크를 10으로 나눈 정수 몫을 `k`라 하면 추가분은 `floor(D × (20 + 2k) / (120 × (20 + k)))`다. `D`의 기준 레벨은 `min(현재 레벨, max(124, 저장된 최고 레벨))`이다. 구간 폭은 다시 실제로 환생해 기록을 남겼을 때 확장된다. 랭크 이득은 10단계마다 올라가고 배율은 2배에 가까워진다.

두 지급을 일반 스와이프에 더하되 기존 레벨 상한을 공유한다. 최근 수입, 최고 스와이프, 직전 폭발 기록, 인증번호 복제와 기록 두 배의 기준에는 더하지 않는다. 기존 앱 가격, 앱 원래 수입 성장, 파일·GB 환생 정산과 패스 구성은 유지했다. 후보에서 기존 아마좀 되먹임은 폭발 원금의 40% 상한을 쓴다. 계정이 보유했던 마지막 앱은 기존 도감이 기억한다. 목표 도중 저장은 이어지며 미완료 목표는 환생과 함께 닫힌다.

## 2. Lv91 저장 대조

터보 시드 4의 56.01일 저장을 배터리 0칸에서 각각 시작했다. 전부 30분과 68번 밀기, 같은 상점·덱 운영, 아마좀 제한을 사용했다.

| 구성 | 30분 후 | 텔레그림 구매 | 목표 지급 횟수 |
|---|---:|---:|---:|
| 아마좀 제한만 | Lv91 | 미구매 | 0 |
| 기존 레벨마다 24회 | Lv92 | 22분 44.5초 | 1 |
| 앱별 8·16·24회 | Lv94 | 7분 0.5초 | 3 |

Lv91→92처럼 격차가 한 레벨이면 첫 8회가 그 관문을 마친다. 24회는 모든 목표에 강제하는 횟수가 아니라 한 앱 구간의 최대 진행 횟수다. [공통 저장](deck-scope-release-data/recovery-pilot/capture-Spend30-4-reset.json) · [같은 저장 30분 CSV](late-growth-loop-data/same-save.csv)

## 3. 168일 짝 비교와 적용 판정

하루 4×15분, 5프로필 × 시드 1·4, 현행 대 통합 후보를 한 번에 168일까지 돌렸다. 84일 값은 같은 실행의 중간 기록이다. 첫 초기화·5·6티어·첫 동기화, 마지막 앱 구매, 구매 뒤 실제로 돈을 쓴 10랭크 계단, 마지막 28일 누적 P 증가율, Lv124 이상인 직전 벽 재도달 시간을 검수한다. 정체일은 하루 누적 P 증가가 0.001자리보다 작은 날이다. 계단 구매일은 코어가 P를 차감한 랭크 구매만 세고 이벤트 무료 강화는 센 값에 포함하지 않는다.

| 프로필 | 마지막 앱 구매 중앙, 현행 → 후보 | 마지막 28일 일평균 성장 범위, 후보 |
|---|---:|---:|
| 무과금 | 143.67 → 80.00일 | +0.221~+0.245자리 |
| 광고 | 115.59 → 79.51일 | +0.217~+0.251자리 |
| 월간 | 67.83 → 58.17일 | +0.276~+0.372자리 |
| 터보 | 72.67 → 48.26일 | +0.270~+0.273자리 |
| 울트라 | 61.09 → 45.26일 | +0.310~+0.371자리 |

| 지표 | 현행 | 후보 |
|---|---:|---:|
| 84일 내 마지막 앱 구매 | 5/10 | 10/10 |
| 168일 최고 레벨의 시드별 범위 | Lv144~791 | Lv187~261 |
| 마지막 앱 구매 이후 10랭크 계단을 실제 산 날 | 716/750 | 1,049/1,050 |
| Lv124 이상 직전 벽 재도달, 시간 비율 중앙값 | 0.421 | 0.421 |
| 위 벽에 직전 회차보다 빨리 재도달 | 302/302 | 428/428 |
| 마지막 28일 누적 P 정체 | 27/280일 | 26/280일 |

첫 초기화·5티어·6티어·첫 동기화의 짝 40개는 모두 일치했다. 모든 계정이 마지막 앱을 현행보다 일찍 샀다. 시드 4의 마지막 앱은 터보 49.00일, 울트라 52.00일이었고, 시드 1은 터보 47.51일, 울트라 38.51일이었다. 마지막 앱의 개별 구매 순서는 경로를 설명하는 관측으로 썼다.

**판정은 파일럿 유지다.** 다음 앱 구매 가능성, 마지막 앱 이후 10랭크 구매, 환생 재도달, 하루 평균 +0.13자리 기준은 이 표본에서 만족했다. 정체 0일 기준은 미달이다. 후보의 정체 26일은 **모두 전날 초기화 또는 동기화로 Lv1에 돌아간 뒤**였다. 26일 전부 실제 10랭크 구매가 있었다. 따라서 이 사례에서 다음 할 일이 없어서 멈춘 건 아니지만, 전 회차 규모의 누적 P가 다시 자릿수로 커지는 시점은 여전히 늦다. 우선 손볼 구간은 초기화·동기화 다음 날의 계승 수입이다. 앱 구매가 막힐 때 받는 연쇄 목표를 늘려 해결할 문제는 아니다.

아마좀 제한까지 포함한 통합 결과라 두 축의 장기 기여도를 따로 추정하지 않았다. 두 시드로 전체 출시 회귀 또는 기존 결제 지표를 재판정하지 않았다. [짝 요약 CSV](late-growth-loop-data/paired.csv) · [현행·후보 일별·환생 원자료](late-growth-loop-data/)

## 4. 재현과 원본 위치

- 판정과 정산은 `core/src/main/kotlin/com/graviton94/notificationcleaner/core/LateChainGoals.kt`의 `settleGate`·`frontier`와 같은 경로 `Engine.kt`의 `swipe`다.
- `core/src/test/kotlin/com/graviton94/notificationcleaner/core/LateChainGoalsTest.kt`에서 중간 레벨업·저장 복원·해금 완료·10랭크 경계·직전 수입 분리를 확인한다.
- `tools/economy-sim/src/main/kotlin/LongGrowth.kt`의 일별 CSV가 `rank_steps_bought`·`gate_paid_p`·`frontier_paid_p`를 기록한다.
- 코어 237개 통과. 원자료 폴더의 일별·환생 CSV는 각 실행의 시드별 파일을 `profile`·`seed` 열과 함께 묶어 gzip으로 압축했다. `paired.csv`의 `growth_per_day_141_168`은 140일 누적 P와 168일 값을 28일로 나눈 log10 증가량이다.

```bash
./gradlew --offline -p core test
./gradlew --offline -p tools/economy-sim installDist
sim=tools/economy-sim/build/install/economy-sim/bin/economy-sim
out=/tmp/dnd-late-growth-repro
mkdir -p "$out"
export SIM_LIVE_RULES=1 SIM_SCREEN_ONLY=1 SIM_DECK_UPGRADE_POLICY=goal
save=docs/balance/deck-scope-release-data/recovery-pilot/capture-Spend30-4-reset.json
SIM_RULES=lateProgressionPilot=true,deckUpgradePilot=true \
  "$sim" late-chain-replay "$save" "$out/same-save.csv" 30
SIM_RULES= "$sim" long-growth "$out/live" 168 2 all 4 15 Best Synergy 1,4
SIM_RULES=lateProgressionPilot=true,lateChainGoalMoves=24 \
  "$sim" long-growth "$out/candidate" 168 2 all 4 15 Best Synergy 1,4
```
