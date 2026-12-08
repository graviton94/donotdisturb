# 후기 연쇄 목표

기준은 `ccr-balance-port`의 `9963592`다. 원본 진단 문서는 [docs/balance/late-income-feedback.md §1–3](late-income-feedback.md)이다. 아마좀 추가금의 수입 되먹임을 제한하면 터보 시드 4의 60일 최고 레벨이 166에서 95로 내려갔다. 다른 덱으로 물리 연쇄를 만들어도 해금까지 진전할 수 있도록 코어에 후기 목표를 넣었다.

## 1. 규칙과 정산

- 동기화를 한 번 이상 한 계정에서 Lv90부터 열린다. 현재 레벨이 환생 전 최고 레벨에 닿아야 하며, 레벨을 올리면 열릴 앱이 남아 있어야 한다. 이 조건을 만족하는 가장 가까운 앱 해금까지 **다음 레벨 하나씩** 진행한다.
- 본편에서 앱·와일드·스팸 줄을 직접 밀어 물리 폭발이 세 번 이상 나오면 1회를 센다. 연쇄 표시 숫자, 샘플 미리보기, 도전판, 카드나 전화 자체를 미는 입력은 집계에 쓰지 않는다. 직접 밀어서 만든 피버 연쇄는 포함한다. 같은 밀기에서 폭발이 더 많이 발생해도 집계는 1회다.
- 첫 유효 입력 직전의 다음 레벨까지 부족한 P를 상한으로 저장한다. 12회·24회 후보 모두 조건 충족 시 **완료 시점에 실제로 부족한 만큼**만 지갑과 회차 P에 들어간다. 기본 스와이프 정산과 합해 기존 한 번 지급 상한 안에서만 지급한다. 일반 수입으로 그 레벨을 먼저 넘으면 해당 단계의 목표 지급은 사라진다.
- 보상은 스와이프 최고 기록, 최근 수입, 최근 폭발 수입과 성장률 표본에 합산하지 않는다. 인증번호·행운 알림·기록 두 배는 일반 스와이프의 값으로 계산한다. 목표로 얻은 더 높은 레벨과 닫힌 회차 P는 기존 환생 규칙을 따른다.
- 진행은 선택 사항인 저장 필드로 남는다. 재접속은 이어지고, 공장 초기화와 동기화는 새 회차를 열어 미완료 진행이 사라진다. 도달한 레벨은 기존 최고 기록을 따라 보존된다. 목표는 게임 가격과 상품을 건드리지 않고 새 영역에 들어갈 때만 도움을 주는 구조다.

## 2. 같은 Lv91 저장 · 30분

터보 시드 4의 56.01일 초기화 직전 저장을 썼다. 모두 배터리 0칸에서 시작했고 상점·덱 선택 정책은 같다. 비교 세 가지 모두 아마좀 보너스를 제한했다. 30분 동안 68번 밀었고, 전체 입력 중 물리 3폭발 이상은 각각 31번이었다.

| 규칙 | 종료 레벨 | 첫 목표 지급 | Lv92 앱 텔레그림 구매 | 지급 단계 |
|---|---:|---:|---:|---:|
| 아마좀 제한만 | 91 | — | — | 0 |
| 연쇄 목표 12회 | 93 | 9분 44초 | 9분 44초 | 2 |
| 연쇄 목표 24회 | 92 | 22분 44.5초 | 22분 44.5초 | 1 |

[저장 원본](deck-scope-release-data/recovery-pilot/capture-Spend30-4-reset.json)과 [30분 원자료](late-chain-goals-data/late-save-30min.csv)를 사용했다.

## 3. 터보 시드 4 · 60일

| 규칙 | 첫 목표 지급 | 마지막 앱 구매 | 최고 레벨 | 누적 P(log10) |
|---|---:|---:|---:|---:|
| 현행 | — | 57.335일 | 166 | 51.451 |
| 아마좀 제한만 | — | — | 95 | 34.186 |
| 아마좀 제한 + 목표 12회 | 48.004일 | 50.501일 | 131 | 41.850 |
| 아마좀 제한 + 목표 24회 | 48.006일 | 51.175일 | 127 | 40.478 |

12회·24회 모두 마지막 앱에 닿으면서 60일 최고 레벨과 누적 P의 급등을 줄였다. 24회 안은 같은 저장에서 새 앱을 사기까지 12회 안보다 약 13분 더 걸린다. 첫 목표 지급은 두 가지 모두 48일차다. 24회 안을 후속 비교의 기준으로 삼았다.

## 4. 다섯 프로필과 덱 강화 교차 비교

84일간 5프로필을 모두 시드 4로 재생했다. 비교 기준은 [기존 출시 시뮬 원장](app-upgrade-pilot-data/live/progress.csv)의 같은 시드다. 프로필별 5·6티어와 첫 초기화·첫 동기화 시각은 기존 원장과 일치했다.

| 프로필 | 현행 마지막 앱 | 24회 첫 지급 | 24회 마지막 앱 | 24회 최고 레벨 |
|---|---:|---:|---:|---:|
| 무과금 | 84일 내 미구매 | 75.002일 | 81.004일 | 124 |
| 광고 | 84일 내 미구매 | 76.002일 | 78.508일 | 126 |
| 월간 | 62.168일 | 50.002일 | 54.336일 | 139 |
| 터보 | 57.335일 | 48.006일 | 51.175일 | 137 |
| 울트라 | 77.007일 | 51.501일 | 54.006일 | 144 |

기존 덱 강화 `goal` 후보는 터보 시드 4에서 84일까지 마지막 앱을 사지 못했다. 아마좀 제한과 연쇄 목표 24회를 함께 적용하니 같은 시드에서 **59.500일에 구매**했다. 이 조합은 60일 최고 Lv124였고, 수입 되먹임 없이 신규 해금 경로가 생겼다.

**운영 기본값은 유지한다.** 마지막 앱에서 울트라가 터보보다 늦는 간격은 19.672일에서 2.831일로 줄었지만 남아 있다. 40~55일 세션 추적에서 다섯 번째 동기화가 터보 46.51일, 울트라 48.18일이었다. 터보는 48.006일에 첫 목표를 정산했다. 울트라는 50.34일에 Lv90에서 초기화한 뒤 다음 회차인 51.501일에 첫 목표를 정산했다. 첫 목표 이후 마지막 앱까지는 오히려 울트라가 **2.51일**, 터보가 **3.17일**이었다. 이 시드에서는 24회 조건의 속도보다 목표 진입 시점이 문제다. 다음 검증에서는 Lv90 직전의 초기화 선택과 동기화 시점을 대조하는 편이 낫다. 한 시드 결과로 16/16이나 과금 단계 역전 기준 전체를 재판정하지 않았다.

84일 누적 P(log10)는 24회에서 월간 43.458·터보 43.625, 현행에서는 114.675·85.352였다. 마지막 앱까지는 빨라졌지만 Lv124 이후 한없이 큰 숫자가 나오는 속도도 낮아졌다. 출시를 검토할 때는 앱 구매일과 장기 자릿수 성장을 따로 확인해야 한다.

[5프로필·덱 강화·진입 추적 원자료](late-chain-goals-data/)

후속 4시드 대조에서 울트라는 두 환생 정책 모두 3/4 먼저 구매했다. 시드 4의 역전은 경로를 추적하는 신호로 쓰고, 이 사례만으로 패스나 연쇄 목표의 출시 여부를 정하지 않는다. [같은 저장의 지급과 환생 선택 대조 §1–3](pass-choice-audit.md)

## 5. 재현과 코드 위치

원본 브랜치 `ccr-balance-port`의 코어 경로는 `core/src/main/kotlin/com/graviton94/notificationcleaner/core/`다. 지급 자격·계산은 `LateChainGoals.kt`의 `current`·`settle`, 원금과 분리되는 지점은 `Engine.kt`의 `swipe`, JSON은 `WebSession.kt`의 `snap`·`outcome`에서 확인할 수 있다. [API 예시](api-changes.md#후기-연쇄-목표-파일럿)

코어 테스트 234개 통과. `core/src/test/kotlin/com/graviton94/notificationcleaner/core/LateChainGoalsTest.kt`는 재접속, 일반 수입과 분리, 완료 시 기존 레벨업 비트, 기본 지급 우선, 스와이프 P 상한, 도전판·이벤트 카드 제외와 초기화를 검증한다.

```bash
./gradlew --offline -p core test
./gradlew --offline -p tools/economy-sim installDist
sim=tools/economy-sim/build/install/economy-sim/bin/economy-sim
out=/tmp/late-chain-repro
mkdir -p "$out"
export SIM_LIVE_RULES=1 SIM_SCREEN_ONLY=1 SIM_DECK_UPGRADE_POLICY=goal
save=docs/balance/deck-scope-release-data/recovery-pilot/capture-Spend30-4-reset.json
SIM_RULES=deckUpgradePilot=true "$sim" late-chain-replay "$save" "$out/late-save-30min.csv" 30
for moves in 12 24; do
  SIM_DECK_SCOPE_PAYMENTS_FROM=54 SIM_RULES=megaBurstBonusPilot=true,lateChainGoalMoves=$moves \
    "$sim" deck-scope-calibration "$out/goal-$moves.csv" 60 1 Spend30:4
done
SIM_RULES=megaBurstBonusPilot=true,lateChainGoalMoves=24,deckUpgradePilot=true \
  "$sim" deck-scope-calibration "$out/deck-goal-24.csv" 60 1 Spend30:4
SIM_RULES=megaBurstBonusPilot=true,lateChainGoalMoves=24 \
  "$sim" deck-scope-calibration "$out/profile-goal-24.csv" 84 1 Free:4,Ads:4,Pass:4,Spend30:4,Spend100:4
SIM_RULES=megaBurstBonusPilot=true,lateChainGoalMoves=24 SIM_DECK_SCOPE_TRACE_FROM=40 \
  "$sim" deck-scope-calibration "$out/entry-trace.csv" 55 1 Spend30:4,Spend100:4
```
