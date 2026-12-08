# 초기화 바로 뒤에 열린 동기화

기준 브랜치는 `ccr-balance-port`, 출발 커밋은 `ad1a843`이다. [docs/balance/prestige-carry-pilot.md §3](prestige-carry-pilot.md#3-장기-판정)의 정체 10일은 모두 전날 세 번째 공장 초기화 뒤 다음 날 첫 세션을 쓰고 나서 동기화한 경우였다.

## 1. 실제 플레이 경로

공장 초기화가 파일을 실제 지급했고, 기존 동기화 이력이 있는 같은 주기에서 **잠겨 있던 동기화가 지금 열렸다면**, `reset()` 응답에 `syncOffer.gb`와 `gbShort`를 담는다. 견적은 기존 레벨·주기·회차 정체 조건과 현재 패스 배율을 그대로 적용한 사용 가능 GB다. 이 응답 이후에도 동기화 여부는 플레이어가 선택한다. 확인하면 기존 `sync()`가 지금 자격과 받을 양을 다시 계산한다. 초기화와 동기화의 영수증도 각각 기존 구조를 쓴다.

프런트에서는 초기화 완료 카드에서만 이 필드를 읽는다. 동기화가 새로 열린 시점을 보여 주고, 기존 동기화 확인 화면으로 가는 선택을 제공한다. 그냥 판으로 돌아가는 선택도 남긴다. [필드와 예시 JSON](api-changes.md#초기화-직후-동기화-안내)

## 2. 백테스트 방법

`SIM_SYNC_AFTER_RESET=1`에서 마지막 앱을 이미 구매한 시뮬 플레이어에게 제안을 보여 주고 즉시 선택하는 경로를 추가했다. 제안은 실제 게임과 같은 코어 함수로 계산하며, 선택하면 초기화한 판에 파일을 먼저 쓰거나 밀기 입력을 하기 전에 기존 동기화 호출을 수행한다. 5개 프로필·시드 1과 4·하루 4×15분·168일을 실행했다. 비교 기준은 [직전 계승 원자료](prestige-carry-pilot-data/)다. 두 쪽의 계승 배율과 후기 수입 설정은 같다.

## 3. 결과와 적용 판정

| 지표 | 기존 선택 | 새로 열린 동기화 즉시 선택 |
|---|---:|---:|
| 마지막 28일 누적 P 증가가 0.001자리 미만인 일수 | 10/280 | **0/280** |
| 마지막 28일 일평균 누적 P 성장, 계정별 범위 | +0.211~0.297자리 | +0.202~0.315자리 |
| 마지막 앱 구매 후 랭크 강화를 한 번 이상 산 날 | 1,047/1,050 | 1,049/1,050 |
| Lv124+ 이전 벽 재도달 활동 시간 비율, 중앙값 | 42.02% (427쌍) | 42.02% (440쌍) |
| 마지막 앱 구매 후 반복 동기화 간격, 중앙값 | 7.33일 (139쌍) | 7.00일 (143쌍) |
| 전체 동기화 중 초기화와 같은 시각에 시행 | 0/201 | 143/205 |
| 84일 안에 마지막 앱 구매 | 10/10 | 10/10 |

첫 초기화·5티어·6티어·첫 동기화·마지막 앱 구매 시각은 10계정에서 모두 일치했다(50/50). 후반 선택의 효과는 정체 제거에 있다. 168일 누적 P 변화는 계정별로 −1.35~+7.92자리였고, 무과금 시드 1의 누적 GB는 74,171→62,619였다. 동기화를 일찍 하는 편이 모든 계정에 이득이라고 안내할 근거는 없다.

**판정**은 완료 카드에 선택지 연결이다. 파일을 더 모을지 바로 동기화할지를 플레이어가 정한다. 예상 GB와 기존 동기화 때 사라지는 항목을 확인 화면에서 보여 준다. 결과는 2시드씩 그리고 후반 성장·계승 후보를 켠 조건에서 얻었다. 즉시 수락률이나 운영 환경에서의 정체일 감소 폭은 이 실험으로 알 수 없다.

## 4. 재현과 코드 위치

```bash
./gradlew --offline -p core test
./gradlew --offline -p tools/economy-sim installDist
export SIM_LIVE_RULES=1 SIM_SCREEN_ONLY=1 SIM_DECK_UPGRADE_POLICY=goal
export SIM_RULES=lateProgressionPilot=true,lateChainGoalMoves=24,prestigeCarryPilot=true
sim=tools/economy-sim/build/install/economy-sim/bin/economy-sim
SIM_SYNC_AFTER_RESET=1 "$sim" long-growth /tmp/post-reset-sync-repro 168 2 all 4 15 Best Synergy 1,4
```

- `core/src/main/kotlin/com/graviton94/notificationcleaner/core/Engine.kt`의 `repeatSyncOfferAfterReset`과 같은 경로 `WebSession.kt`의 `act`가 초기화 응답의 안내를 만든다.
- `tools/economy-sim/src/main/kotlin/Daily.kt`의 `playDays`가 별도로 확인한 뒤 수락하는 경로를 같은 코어로 재현한다.
- `core/src/test/kotlin/com/graviton94/notificationcleaner/core/InfiniteGrowthTest.kt`의 `paidFactoryResetOffersNewlyOpenedSyncWithoutTakingIt`에서 잠금, 별도 확인, 견적과 실제 지급, 중복 지급 거부를 검증한다.
- 코어 테스트 240개가 통과했다. 원자료는 [실행 설정](post-reset-sync-data/parameters.txt), [계정별 짝 비교](post-reset-sync-data/paired.csv), [정체일](post-reset-sync-data/stall-days.csv), [관측 시각](post-reset-sync-data/milestones.csv), [일별 성장](post-reset-sync-data/daily.csv.gz), [환생 기록](post-reset-sync-data/prestige.csv.gz)에 있다.

## 5. 후속 구현 — 영구 강화까지 보고 동기화 선택

두 갈래의 168일 환생 원장을 지급 상한 `32 × (이번 동기화 번호)²`로 다시 분류했다. `paid`는 패스 가산 전 GB다. 첫 동기화는 이 곡선을 쓰지 않아 집계에서 제외했다.

| 프로필 | 초기화 직후 선택을 켠 반복 동기화 | 하한 지급 | 하한과 상한 사이 | 상한 지급 |
|---|---:|---:|---:|---:|
| 무과금 | 35 | 11 | 2 | 22 |
| 광고 | 40 | 14 | 2 | 24 |
| 월간 | 39 | 5 | 5 | 29 |
| 터보 | 40 | 0 | 1 | 39 |
| 울트라 | 41 | 0 | 0 | 41 |
| 합계 | 195 | 30 | 10 | 155 |

기존 선택도 191건 중 151건이 상한이었다. 무과금 시드 1에서 빠진 11,552 GB는 기존 갈래의 19번째 동기화(162.51일) 한 건이다. 즉시 선택 갈래는 168일까지 18회를 완료했고, 두 갈래의 18번째까지 지급 총액은 62,619 GB로 같았다. 상한에 이미 닿은 판에서는 같은 회차를 더 키워도 기본 GB가 늘지 않는다. 확인 화면에서는 **현재 동기화로 새로 살 수 있는 영구 강화와 잃게 될 현재 판의 자원**을 함께 보여 준다. [기존 원장](prestige-carry-pilot-data/prestige.csv.gz) · [즉시 선택 원장](post-reset-sync-data/prestige.csv.gz)

확인 단계에서 기존 동기화 엔진으로 다음 판을 계산해 백업파일·P·백업 강화 손실, 실제 지급량, 동기화 전후 구매 가능 여부를 제공한다. 영구 강화 하나를 고르면 같은 코어 응답 안에서 동기화와 구매를 함께 확정한다. 가격·랭크·지갑 견적이 달라졌거나 이미 사용한 회차의 요청은 동기화부터 취소한다. 동기화만 하는 기존 선택과 보상 수식은 유지한다. [화면 인계와 예시 JSON](api-changes.md#동기화-확인-견적과-영구-강화)

`./gradlew --offline -p core test`에서 243개가 통과했다. 신규 `CloudSyncPlanTest.kt`는 패스 적용 지급량, 동기화로 처음 열리는 슬롯 강화의 즉시 구매, 저장 복원과 재전송, 예산 부족과 변경된 견적의 동기화 철회, 잠금 상태를 검증한다.
