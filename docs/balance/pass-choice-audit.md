# 터보·울트라의 혜택과 환생 선택 대조

기준 브랜치는 `ccr-balance-port`, 출발 커밋은 `60a2058`이다. 직전 보고서는 [docs/balance/late-chain-goals.md §4](late-chain-goals.md#4-다섯-프로필과-덱-강화-교차-비교)다. 한 시드의 앱 구매 순서를 패스 설계 실패로 본 판정을 정정한다. 성장 재화를 꾸미기에 쓰거나 다른 운영을 선택한 플레이어의 순서는 보장 대상에서 뺀다.

## 1. 같은 상태에서 실제 지급

Lv91 실제 저장에서 다른 조건을 고정한 채 터보와 울트라만 바꿔 지급했다. 동기화는 시드 4에서 각각 다섯 번째 동기화가 실제 가능했던 두 저장을 사용했다. 각 행은 같은 출발 상태로 돌아가 해당 행동만 실행한 결과다.

| 지표 | 터보 | 울트라 | 차이 |
|---|---:|---:|---:|
| 하루 패스 수령 데이터 | 60 | 260 | +200 |
| 같은 줄을 직접 민 P | 45,531,891,062,842 | 45,531,891,062,842 | 동일 |
| 4시간 부재 정산 P | 약 3.03×10²⁸ | 약 1.04×10²⁹ | ×3.43 |
| 공장 초기화로 받은 파일 | 3,680,775,025,494 | 8,413,200,058,272 | ×2.286 |
| 다섯 번째 동기화로 받은 사용 가능 GB | 1,400 | 3,200 | ×2.286 |
| 다섯 번째 동기화로 오른 누적 GB | 800 | 800 | 동일 |

직접 수입의 패스 가산은 둘 다 상한에 닿는다. 부재 4시간의 배율 차는 오프라인 시간 8÷3.5와 울트라 정산 ×1.5에서 나온다. 동기화 보너스는 사용 가능 GB를 늘린다. 평생 GB는 다음 동기화 지급 계산에 쓰는 기본분만 기록한다. [지급 원자료](pass-choice-audit-data/same-state.csv)

## 2. 실제 혜택이 보이는 환생 견적

초기화·동기화 시트의 “받을 양”이 백업 부스트와 패스 배율을 적용하기 전 기본량을 읽고 있었다. 실제 지갑에는 보너스까지 들어갔다. 지급과 견적이 같은 코어 함수를 쓰게 하고 `snapshot().prestigePayout`에 실제 지급 예상치를 추가했다. 예를 들어 §1의 두 동기화 저장에서 기존 기본 견적은 두 패스 모두 800 GB이고, 새 견적은 터보 1,400 GB·울트라 3,200 GB다. 기존 필드는 기본량을 계속 제공한다.

코어 테스트 **235개 통과**. 새 테스트는 초기 잠금, 두 패스, 백업 부스트 중첩, 만료 시점, 실제 지급과 일치, 누적 GB의 기존 처리까지 확인한다. 화면 세션에는 사용자에게 보여 주는 양만 새 필드로 바꾸도록 인계한다. [필드와 JSON 예시](api-changes.md#실제-환생-지급-견적)

## 3. 초기화·동기화 선택의 영향

시드 1~4, 터보·울트라, 84일 이내 마지막 앱 구매까지 재생했다. 하루 4×15분, 기존 덱·성장 지출 정책, 아마좀 보너스 제한과 후기 연쇄 목표 24회를 공통으로 사용했다. 지연 정책은 후기 연쇄 목표가 열려 있고 환생을 실행하려는 첫 시점에 그 회차의 환생을 한 번 건너뛴다. 다음 판단 시점에 기존 정책을 다시 쓴다. 서로의 정책을 따라가거나 꾸미기에 쓴 데이터는 없다.

| 시드 | 터보 즉시 | 울트라 즉시 | 터보 한 세션 뒤 재평가 | 울트라 한 세션 뒤 재평가 |
|---|---:|---:|---:|---:|
| 1 | 50.00일 | 41.17일 | 49.00일 | 41.17일 |
| 2 | 53.50일 | 36.50일 | 53.33일 | 35.50일 |
| 3 | 66.17일 | 40.17일 | 65.00일 | 40.50일 |
| 4 | 51.18일 | 54.01일 | 53.00일 | 55.00일 |
| 중앙값 | 52.34일 | 40.67일 | 53.17일 | 40.84일 |

울트라는 두 정책에서 모두 **3/4** 먼저 구매했다. 네 쌍의 도달일 차이 중앙값은 울트라가 즉시 정책에서 12.92일, 지연 정책에서 12.83일 앞섰다. 지연이 구매를 앞당긴 경우는 8개 경로 중 4개였다. 시드 4 울트라는 지연으로 첫 목표 지급이 51.50일에서 50.50일로 당겨졌지만, 이후 다시 환생하면서 마지막 앱 구매는 54.01일에서 55.00일로 밀렸다. 한 번의 진척과 그 회차를 닫았을 때 얻는 장기 수입을 함께 봐야 한다.

**판정:** 패스 수치를 올리거나 연쇄 목표가 보이면 무조건 환생을 미루는 규칙을 추가할 근거는 없다. 출시 검수는 동일 상태에서 상위 패스의 혜택이 제대로 들어오는지, 실제 성장에 투자하는 플레이 방식에서 상위 패스가 얼마나 시간을 아끼는지로 본다. 같은 시드의 순서 역전은 환생·덱·지출 경로를 추적하는 신호다. 이 4시드 대조는 84일 전체 출시 기준이나 Lv124 이후 성장 판정을 대신하지 않는다. [도달일과 선택의 원자료](pass-choice-audit-data/)

## 4. 재현과 원본 위치

```bash
./gradlew --offline -p core test
./gradlew --offline -p tools/economy-sim installDist
export SIM_LIVE_RULES=1 SIM_SCREEN_ONLY=1 SIM_DECK_UPGRADE_POLICY=goal
export SIM_RULES=megaBurstBonusPilot=true,lateChainGoalMoves=24
sim=tools/economy-sim/build/install/economy-sim/bin/economy-sim
save=docs/balance/deck-scope-release-data/recovery-pilot/capture-Spend30-4-reset.json
"$sim" pass-choice-audit /tmp/pass-choice-repro "$save" 4
```

- `tools/economy-sim/src/main/kotlin/PassChoiceAudit.kt`의 `passChoiceAudit`과 `Daily.kt`의 `DailyAudit.deferPrestige`가 두 정책을 재현한다.
- `core/src/main/kotlin/com/graviton94/notificationcleaner/core/Engine.kt`의 `resetFilesWithBooster`·`applyPrestigePass`가 실지급과 견적을 계산한다. 같은 경로의 `WebSession.kt` `snap`에서 화면 응답을 만든다.
- `core/src/test/kotlin/com/graviton94/notificationcleaner/core/InfiniteGrowthTest.kt`의 `prestigePreviewMatchesSpendablePayoutWithBoostPassAndExpiry`가 화면 견적과 코어 지급을 대조한다.
