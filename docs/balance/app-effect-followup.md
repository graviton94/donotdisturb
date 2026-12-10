# 앱 고유능력 후속 — 캔디런 주기, 아마좀 재증폭, 실제 덱 대조

작업 기준은 `ccr-balance-port` `affa0c462adf5dc82dca1590c373ceab308343c1`이다. 화면 브랜치 `ccr-9efafd3c-bh5fdz`의 `4c7a6edfc0a92438b1e72fc313f2191e525eb210`가 이미 들어 있다.

## 1. 운영 반영 · 캔디런

스와이프를 처리하기 전 횟수로 4번째 밀기를 판정하는 조건을 `swipes % 4 == 3`으로 수정했다. 따라서 4·8·12번째 밀기가 후보다. 첫 물리 폭발이 캔디런이고 입력 전 배터리가 8칸 이하일 때만 1칸을 반환한다. 고정 판에서 64번째는 반환, 65번째와 배터리 9칸에서 시작한 밀기는 일반 소모로 확인했다. 한·영 효과 뜻은 기존 문구와 맞는다.

## 2. 파일럿 · 아마좀의 실제 지급과 재증폭 분리

장기 성장 중 받는 아마좀의 최근 2분 수입 보상을 `megaIncomeIsolationPilot`에서 분리했다. 현재 밀기의 지갑·회차 P와 상한은 기존과 같은 총 지급으로 계산한다. 다음 수입 표본, 환생 리듬 계산, 직전 폭발 메아리, 인증번호·행운 알림의 원금, 최고 기록 두 배의 기준에는 그 보상분을 넣지 않는다. 초기 장착 효과인 앱 가격 0.2% 보상은 이 파일럿 범위에서 빠진다.

각 곱연산 뒤 보상분은 전체 지급과 보상분을 뺀 지급을 각각 정수로 계산한 차이다. 이 방식으로 일반 부분의 반올림과 상한을 함께 보존한다. 시뮬레이터 광고 보상도 실제 앱과 같이 코어의 최고 기록을 읽는다. 고정 판에서 첫 밀기의 보상·지갑·회차 P·폭발 열이 일치하고, 저장 후 불러와 인증번호를 밀어도 아마좀 지급분이 다시 복제되지 않음을 확인했다.

| 터보 시드 4, 60일 | 첫 5티어 | 첫 동기화 | 마지막 앱 | 최고 레벨 | 누적 P 자릿수 |
|---|---:|---:|---:|---:|---:|
| 현행 | 1.00일 | 21.01일 | 57.33일 | 166 | 51.49 |
| 보상 분리 | 1.00일 | 21.01일 | 미구매 | 108 | 36.15 |
| 보상 분리 + 후기 연쇄 목표·계승 후보 | 1.00일 | 21.01일 | 49.00일 | 133 | 41.84 |

초기화 횟수 29회와 동기화 6회는 세 경로에서 같았다. 분리만으로는 Lv124 이후를 대체할 수 없다. 세 번째 경로가 후기 진행을 회복했으므로 **파일럿으로 유지**한다. 후기 경로 두 가지와 기존 아마좀 제한을 함께 켠 구성이라 49일 결과를 개별 손잡이의 기여로 해석할 수 없다. 기존 메아리·기록·평균 수입이 들어 있는 오래된 저장에서 파일럿을 켤 경우 전환 첫 회차와 재실행도 별도 검증이 필요하다. [현행·분리·결합 원자료](app-effect-followup-data/)

## 3. 실제 스와이프 덱 비교

두 저장의 같은 회차·보유 앱·강화·카드에서 상점의 정적 평가로 고른 수입 덱과 조작형 앱 3개 또는 복귀형 앱 3개를 먼저 장착한 덱을 비교했다. 선택한 앱을 넣은 뒤 나머지 슬롯은 같은 정적 평가로 채웠다. 15분 부재 후 같은 조작·에너지·연출 대기 규칙으로 밀었다. 카드나 상점 구매 정책은 새로 넣지 않았다. 표의 자릿수는 실제 밀기로 지갑에 받은 총 P의 log10이며 오프라인 정산은 별도다.

| 저장 | 덱 | 첫 45초 P 자릿수 | 15분 P 자릿수 | 밀기 | 물리 폭발 | 물리 3폭발 이상 밀기 |
|---|---|---:|---:|---:|---:|---:|
| Lv91 | 수입 | 14.361 | 27.864 | 68 | 182 | 31 |
| Lv91 | 판 조작 | 14.187 | **28.160** | 63 | **200** | **35** |
| Lv91 | 복귀 | **14.434** | 14.926 | 46 | 148 | 22 |
| Lv126 | 수입 | 31.305 | 32.275 | 49 | 212 | 31 |
| Lv126 | 판 조작 | **31.995** | **34.961** | **93** | **500** | **64** |
| Lv126 | 복귀 | 31.499 | 32.306 | 49 | 212 | 31 |

조작 덱의 중심은 쿠키크러쉬·배다른민족에 Lv91의 손전등 또는 Lv126의 큐글맵스를 더한 조합이다. Lv91에서 수입 덱의 스팸 종료는 48/68, 조작 덱은 13/63이었다. Lv126에서는 조작 덱이 93번 밀어 배터리와 판 배치의 영향이 더 크게 나타났다. 이 실험으로 세 앱 중 누가 결과를 만들었는지 구분할 수 없다. 복귀 덱의 45초는 14~15회 입력을 한 묶음이므로 3회만 미는 가벼운 플레이로 일반화할 수 없다. [덱·정확한 지급 P 원자료](app-effect-followup-data/deck-replay.csv)

다음 효과 후보의 우선순위는 판 개입과 복귀 효과의 역할 분리다. 큐글·챗GTP에는 서로 다른 판 선택 기능을 검토하고, 모모모·에어방앤방은 일일 첫 폭발 배수가 동시에 겹치는 구조부터 분리한다. 후속 시험은 두 조작 덱에서 한 앱씩 교체해 추가 스와이프·물리 폭발·P의 기여를 따로 본다. 60일 한 시드와 저장 두 개의 결과로 출시용 결제 단계나 전체 68종 강도를 재판정하지 않는다.

## 4. 재현

```sh
./gradlew --offline -p core test
./gradlew --offline -p tools/economy-sim installDist
export SIM_SCREEN_ONLY=1 SIM_LIVE_RULES=1
sim=tools/economy-sim/build/install/economy-sim/bin/economy-sim
mkdir -p /tmp/dnd-effect-followup
SIM_RULES= "$sim" deck-scope-calibration /tmp/dnd-effect-followup/live.csv 60 1 Spend30:4
SIM_RULES=megaIncomeIsolationPilot=true \
  "$sim" deck-scope-calibration /tmp/dnd-effect-followup/isolated.csv 60 1 Spend30:4
SIM_RULES=megaIncomeIsolationPilot=true,lateProgressionPilot=true,lateChainGoalMoves=24,prestigeCarryPilot=true \
  "$sim" deck-scope-calibration /tmp/dnd-effect-followup/isolated-with-path.csv 60 1 Spend30:4
SIM_RULES= "$sim" app-effect-replay /tmp/dnd-effect-followup/deck-replay.csv \
  docs/balance/deck-scope-release-data/recovery-pilot/capture-Spend30-4-reset.json \
  docs/balance/prestige-carry-pilot-data/lv126-before-reset.json
```

코어 원본은 `core/src/main/kotlin/com/graviton94/notificationcleaner/core/Engine.kt`의 `swipe`, 후보 스위치는 같은 경로의 `Rules.kt`다. 덱 재생은 `tools/economy-sim/src/main/kotlin/AppEffectReplay.kt`다.
