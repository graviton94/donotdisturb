# 후반 재도달 보정과 스와이프 수입 분리

2026-12-05, `ccr-balance-port` 기준 `4d43b1a788bf78c1924c9bf9295be0a405b5d41f`의 개발 제안 §2-1을 검증했다. 질문은 두 가지다. 직전 회차 기록을 넘긴 P를 실제 밀기로 만들 수 있었는가. 그 직후에 보유 앱 한 칸을 바꿔 다음 레벨을 살 만큼 벌 수 있는가.

## 1. 같은 밀기에서 보정 전후를 분리

기존에 만든 시뮬레이터 JAR에서 광고 시드 3·터보 시드 7의 현행과 한 세션 연기를 각각 재생했다. 무과금 시드 3과 월간 시드 7도 현행으로 함께 돌렸다. 화면 행동 기준, 하루 4회 × 15분, 최대 168일, 첫 마지막 앱 구매에서 종료한다. 여섯 경로 모두 기존 마지막 앱 구매일과 소수점 일곱 자리까지 일치했다. 기존 수치의 원본은 `ccr-balance-port` `5f69d21`, `docs/balance/late-reset-audit.md` §2–4다. [이전 보고서](late-reset-audit.md)

1. 직전 저장 벽이 Lv99~123인 회차에서, 스와이프가 그 벽을 처음 넘긴 순간의 시작 판을 복제한다.
2. 복제본의 `prestigeRhythm.wallActiveMs`만 0으로 만들어 `replayFloor`를 끈다. 같은 `rowId`, 시각, 난수, 시작 판에서 같은 밀기를 실행한다. 복제본의 결과는 본 경로로 돌려보내지 않는다.
3. 실제 지급 `SwipeOutcome.earned`에서 복제본의 지급을 뺀 값이 그 밀기에 보정으로 더 받은 P다. 양쪽 정산에 기존 과열 상한을 적용한다. 여기서 **보정 없는 지급**은 피버·카드·기존 배율을 포함한 스와이프 지급이다. 지갑에서 보류하거나 풀어 주는 P, 출석, 미션, 광고, 오프라인 지급은 합산하지 않는다.
4. 그 밀기 직후 다음 레벨까지 남은 P를 기록한다. 이후 스와이프 지급만 합산하고, 다음 레벨·초기화·동기화·이어지는 두 번째 세션 종료 중 먼저 온 경계에서 관측을 끝낸다. 다음 레벨이 스와이프 외 지급으로 열리는 경우도 있어, `레벨 도달`과 `스와이프만으로 채운 P 비율`을 분리한다.

기준 코드 `ccr-balance-port` `f56129763d77b60510b977ca338a1e6ff691ff5b`의 `Engine.kt`에서 재도달 보정, 과열 상한, `runEarned`와 성장률에 쓰는 별도 기초수입을 확인했다. [보정 L647–657](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/main/kotlin/com/graviton94/notificationcleaner/core/Engine.kt#L647-L657) · [스와이프 정산 L1393–1436](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/main/kotlin/com/graviton94/notificationcleaner/core/Engine.kt#L1393-L1436)

## 2. 직전 벽을 넘은 뒤 얼마나 벌었나

| 프로필·시드 | 정책 | 벽을 처음 넘긴 건수 | 보정 P가 실제 추가된 건수 | 그 지급 중 보정 비중 중앙 | 보정 후 초기화로 끝난 건수 | 다음 레벨 P 중 이후 스와이프로 채운 비율 중앙 |
|---|---|---:|---:|---:|---:|---:|
| 광고 3 | 현행 | 23 | 22 | 99.999998% | 22 | 0.000853% |
| 터보 7 | 현행 | 19 | 19 | 99.999999% | 18 | 0.000267% |
| 광고 3 | 한 세션 연기 | 16 | 14 | 99.999998% | 13 | 0.002090% |
| 터보 7 | 한 세션 연기 | 11 | 9 | 99.999999% | 8 | 0.002441% |

마지막 두 열은 보정이 개입한 뒤 같은 회차에서 초기화로 관측을 끝낸 표본이다. 현행 두 경로의 42건 중 41건에서 복제본보다 더 지급됐다. 무과금 3과 월간 7은 마지막 앱을 각각 85.34일과 80.50일에 샀고, 측정 범위에서 `스와이프로 Lv99~123의 직전 벽을 넘는 순간`은 0건이었다. 비교 상대가 다른 방식으로 성장한 경로의 수입을 이 표에서 0으로 간주하지 않는다.

현행 반복 초기화 구간에서는 보정이 기록 돌파 P를 공급했고, 바로 뒤 스와이프가 다음 레벨 지출에 기여한 몫은 작았다. 한 세션 연기는 해당 몫을 늘렸지만 두 위험 시드의 마지막 앱 역전을 해소하지 못했다. 이 대조는 두 시드의 근접 원인을 좁힌다. 최초 덱 격차의 발생 원인이나 전체 프로필에서 역전이 발생하는 확률은 이 표로 추정하지 않는다. [스와이프 원자료](late-income-crossings.csv)

## 3. 보유 앱 한 칸 교체 시험

같은 현행 두 경로에서 재도달 보정이 실제로 지급된 직후 판을 저장한다. 기존 덱과, 보유한 다른 앱 한 칸을 끼워 넣었을 때 `deckValuation`이 가장 높아지는 덱을 비교한다. 슬롯 수·카드·지갑·시작 난수를 맞췄다. 현재 덱을 앞서는 견적이 없으면 `no_better_quote`로 기록한다.

시작 시점부터 15분, 3초마다 기존 `bestTarget` 입력을 시도하고 가능한 피버를 켠다. 두 덱에 각각 같은 행동 선택 기준을 적용한다. 이 비교에는 상점·광고·미션과 연출 시간 비용을 넣지 않았다. 보충은 각 덱대로 갈라질 수 있으므로 실제 입력 횟수와 기준 덱·교체 덱의 순수 스와이프 P를 둘 다 기록했다. 기존 견적과 덱 장착의 원본은 `ccr-balance-port` `f561297`, `Engine.kt`다. [덱 평가 L590–609](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/main/kotlin/com/graviton94/notificationcleaner/core/Engine.kt#L590-L609) · [장착 L1946–1951](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/main/kotlin/com/graviton94/notificationcleaner/core/Engine.kt#L1946-L1951)

| 프로필·시드 | 보정이 실제 추가된 판 | 견적이 높은 교체안 있음 | 실제 15분 스와이프 P 상승 | 교체안이 다음 레벨 P를 채운 최대 비율 | 교체로 개선된 충당률 최대값 |
|---|---:|---:|---:|---:|---:|
| 광고 3 | 22 | 7 | 5/7 | 0.001084% | +0.000002842%p |
| 터보 7 | 19 | 2 | 1/2 | 약 2.81 × 10⁻¹⁹% | 약 +9.95 × 10⁻²²%p |

41건 중 견적이 더 높은 교체안은 9건, 구간 수입이 실제로 오른 것은 그중 6건이었다. 한 칸 교체만으로는 관측한 다음 레벨 P 격차를 거의 줄이지 못했다. 견적 상승과 판에서의 수입 상승이 항상 일치하지도 않았다. 최선 교체안을 고를 때는 현재 덱의 장착 조언에 쓰는 견적을 썼다. 모든 덱과 실제 상점 구매를 탐색하는 검증은 별도 범위다. [덱 시험 원자료](late-income-deck-trial.csv)

## 4. 다음 후보와 채택 판정

**다음 후보는 같은 P 예산을 처음부터 다르게 배분해서 실수입이 따라올 수 있는지 확인하는 실험이다.** 우선 벽을 넘기기 전 세션의 같은 상태와 예산에서 실제로 살 수 있는 강화 수와 수입을 잰다. 기존 우선순위인 `upgradeEarnGain / P 가격`과, 이 값에 최근 실제 해당 앱을 터뜨린 빈도를 반영한 순위를 비교한다. 슬롯·초기화 시점·보상·구매 예산은 공통으로 둔다. 표본이 부족한 앱에는 기존 견적을 쓴다. 어떤 배분에서도 다음 레벨 P 격차를 메우기 어렵다면, 앱 단계별 수입 곡선과 P 견적 사이의 격차를 분해한다. `ccr-balance-port` `f561297`, `tools/economy-sim/src/main/kotlin/EconomySim.kt`의 `upgradePriority`와 `spendVeteranUpgrades`가 출발점이다. [기존 강화 우선순위 L43–51](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/tools/economy-sim/src/main/kotlin/EconomySim.kt#L43-L51) · [후반 강화 배분 L134–170](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/tools/economy-sim/src/main/kotlin/EconomySim.kt#L134-L170)

순서는 위험 두 시드에서 보정 종료 다음 두 세션의 P 충당률 확인, 좋은 후보만 5프로필 × 8시드 재생이다. P 충당률이 전진하고 84일 프로필별 마지막 앱 구매율, 첫 5·6티어 순서가 유지되며, 168일 마지막 앱 역전이 기준 10/32보다 줄어드는 경우 운영 제안으로 올린다. 이 조건은 다음 시험의 판정 기준이다. 이번에 확인한 6회 재생과 한 칸 덱 비교를 40시드 출시 판정으로 확대 해석하지 않는다.

## 5. 재현 범위

기존 시뮬레이터 배포 폴더의 JVM 라이브러리를 사용해 외부 관측기 `ReplayIncome.java`를 실행했다. 앱·코어 소스, Gradle 빌드 설정, 운영 규칙의 변경 없이 실행한 진단이다. 관측에 쓴 `economy-sim.jar`의 SHA-256은 `76b904867b509b91d12566581e31dd49197340d25852f77239651bb0f35aadbe`다. 동일한 관측기는 `SIM_SCREEN_ONLY=1 SIM_LIVE_RULES=1`로 실행하고, 인자는 다음과 같다.

```text
지급 분리  Free:3:baseline Ads:3:baseline Pass:7:baseline Spend30:7:baseline Ads:3:hold Spend30:7:hold
덱 비교    Ads:3:baseline Spend30:7:baseline   (DND_SWAP_PROBE=1)
```

원자료의 `replay_p`는 `paid_p - ordinary_p`다. 벽을 넘긴 스와이프의 지급은 `post_cross_swipe_p`에 포함하지 않는다. 덱 시험에서 `no_better_quote`의 0은 미실행 표시이며, 실제 수입이 0이었다는 뜻은 아니다.

기존 배포 폴더가 있는 체크아웃에서, 기준 기록을 읽은 실행 명령은 아래와 같다. 덱 시험은 `DND_SWAP_PROBE=1`과 표의 두 현행 인자를 적용하며 `stderr`의 `SWAP` 행을 사용한다.

```sh
SIM_SCREEN_ONLY=1 SIM_LIVE_RULES=1 java -cp 'tools/economy-sim/build/install/economy-sim/lib/*' ReplayIncome.java Free:3:baseline Ads:3:baseline Pass:7:baseline Spend30:7:baseline Ads:3:hold Spend30:7:hold
```
