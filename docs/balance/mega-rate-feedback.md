# 아마좀 정산의 최근 수입 반영률

## 1. 어떤 연결을 바꿨나

현행 아마좀(`mega`)은 장기 성장에서 자기 폭발마다 최근 분당 수입의 2분치를 지급한다. 받은 보너스가 다시 최근 수입에 들어가므로 다음 아마좀 폭발의 보너스도 커진다. 앞서 시험한 `megaIncomeIsolationPilot`은 이 연결과 함께 메아리·스와이프 기록·인증번호의 복제 원금, 환생 리듬 입력까지 분리했다. 터보 한 시드가 후기 진행을 놓쳤지만 어느 경로가 손실을 만들었는지는 그 시험으로 알 수 없었다. 원본은 `ccr-balance-port` `fdb42a3d5d840a3c28f19e94209da4f4415caa8b`의 `docs/balance/app-effect-followup.md` §2다.

새 `megaRateFeedbackPermille`은 기존 샘플에 포함되는 아마좀 추가금 일부만 빼는 v3 본편 실험이다. 폭발 지급, 첫 스와이프에서 지갑·레벨에 들어가는 P, 메아리·인증번호·기록 두 배 기준, 수입 감속 신호는 기존 정산대로다. 기본값 1,000은 현행, 0은 최근 수입 샘플에만 아마좀 추가금을 넣지 않는다. 기존 전면 분리 모드가 켜졌으면 그 동작을 우선한다.

피버가 아닌 밀기에서 `A`를 샘플 상한까지 들어온 일반 점수, `B`를 같은 상한에서 추가금이 더 만든 샘플 점수, `f`를 천분율로 놓으면 샘플은 `A + floor(B × f / 1,000)`이다. 기존 부스트 정규화와 180밀기 평활은 그대로 적용한다. 이 상한은 샘플에 실제 남는 몫만 줄이기 위한 것이다. 다른 보너스가 지갑을 통해 다음 회차에 미치는 간접 영향까지 없어지지는 않는다.

상한·부스트를 생략하고 아마좀 폭발이 밀기당 한 번이라고 하면, 이 항이 이전 분당 수입에 주는 계수는 현행 `219/180`, 75% `209/180`, 50% `199/180`이다. 둘 다 반복 증폭을 늦춘다. 실제 상한과 밀기당 적립 횟수까지 고려해야 하므로, 이 계수를 무한 성장 안정성으로 해석하지 않는다.

현행의 상세 산식과 아마좀 원금 급등 원장은 `ccr-balance-port` `87b3efb`에서 시작한 [후기 수입 분석 §1–4](late-income-feedback.md)에 있다.

## 2. 같은 판과 기존 병목 시드

고정판 테스트는 같은 첫 폭발에서 실제 보너스·지갑·회차 P·폭발 순서·메아리·기록을 대조한다. 50%와 0%에서도 전부 일치하고, 다음 저장의 수입 샘플만 낮아졌다. 저장을 다시 열어 인증번호를 밀었을 때도 그 첫 밀기의 기존 복제 원금이 유지됐다. 0%의 샘플은 기존 전면 분리와 같았으며, 전면 분리를 함께 켜면 기존 전면 분리 결과를 그대로 쓴다.

두 기존 저장에서 수입 중심·판 조작·복귀 덱을 각 15분씩 재생했다. Lv91 표본에서는 아마좀을 장착한 덱이 없어서 결과가 일치했다. Lv126의 세 덱은 아마좀을 장착했다. 같은 덱에서 물리 폭발 수는 현행과 반영률 네 가지 모두 같았다. 판 조작 덱에서는 500폭발이 났고, 15분 지급 P의 log10은 현행 34.961, 90% 34.664, 75% 34.211, 50% 33.444, 0% 32.031이었다. 이 차이는 재생 도중 바뀐 다음 수입 표본에서 쌓였다. [덱 재생 CSV](app-effect-refresh-data/mega-rate-replay.csv)

| 터보 시드 4, 60일 | 마지막 앱 구매일 | 최고 레벨 | 누적 P log10 | 첫 동기화 |
|---|---:|---:|---:|---:|
| 현행 100% | 57.33 | 166 | 51.486 | 21.01 |
| 90% | 57.33 | 179 | 55.399 | 21.01 |
| 75% | 57.50 | 152 | 47.350 | 21.01 |
| 50% | 58.00 | 134 | 41.904 | 21.01 |
| 0% | 미도달 | 98 | 35.026 | 21.01 |

56일까지 누적 P log10은 모두 34.889로 같았다. 이 시드에서는 기록·인증번호를 살려도 수입 샘플의 추가금을 전부 빼면 후기 진행이 멈췄다. 반면 반영률 50%는 마지막 앱을 16.05시간 늦추면서도 60일 안에 도달했다. 90%의 60일 누적 P는 오히려 현행보다 컸다. 직접 반영률이 낮다는 이유로 장기 P까지 항상 낮다고 판정할 수 없다. [60일 원자료](app-effect-refresh-data/mega-rate-60.csv)

## 3. 두 번 이상 터진 밀기만 조정한 후보

현행 터보 시드 4의 후기 원장에서 아마좀 보너스가 포함된 Lv94 이후 지급 253건 중 161건은 아마좀 폭발이 한 번이었다. 지급 상위 20건만 보면 11건에서 아마좀이 같은 밀기에 두 번 이상 터졌다. 원장이 큰 지급을 중심으로 표본화되어 전체 밀기의 발동률과는 다르다.

`megaRateFeedbackFromBursts=2`에서는 그 밀기의 아마좀 추가금이 두 번 이상일 때만 최근 수입 표본 반영률을 낮춘다. 한 번만 터진 밀기의 정산과 다음 수입 표본은 현행이다. 중첩 경로가 켜져도 그 밀기의 P·레벨·폭발·기록은 현행과 같다. 한 번·두 번이 터지는 고정판으로 대조했다.

Lv126 판 조작 덱의 15분 지급은 현행 log10 34.961, 두 번 이상일 때만 50%를 적용하는 후보 34.044다. 두 갈래 모두 500회 물리 폭발이 났다. 따라서 보충·폭발 순간은 유지하고 같은 스와이프의 다음 수입 표본에 쌓이는 효과를 낮춘 비교다.

## 4. 84일 검증과 운영 판정

v3에서 화면으로 가능한 행동만 사용했다. 프로필 5종, 시드 1–8, 하루 15분씩 4회다. 각 시드에서 같은 입력 선택 방식과 덱 정책으로 현행과 세 후보를 비교했다. 표는 84일 내 마지막 앱 구매 시드 수다.

| 프로필 | 현행 | 반영률 50% | 반영률 75% | 한 밀기 두 폭발부터 50% |
|---|---:|---:|---:|---:|
| 무과금 | 0/8 | 0/8 | 0/8 | 0/8 |
| 광고 | 1/8 | 0/8 | 0/8 | 0/8 |
| 월간 | 4/8 | 4/8 | 4/8 | 4/8 |
| 터보 | 5/8 | 2/8 | 2/8 | 4/8 |
| 울트라 | 6/8 | 6/8 | 6/8 | 6/8 |

세 후보 모두 5·6티어 도달일은 시드별로 같았고, 각 티어에서 인접 과금 단계의 역전·동률은 0/32였다. 첫 동기화 시각도 현행과 같았다. 마지막 앱에서는 일괄 감쇠 시 과금 단계 역전이 6→4쌍으로 줄었지만, 양쪽 다 미도달인 쌍도 13→18로 늘었다. 두 폭발 후보는 역전 6쌍, 양쪽 미도달 15쌍이다. 이런 역전 수만으로는 진행이 개선됐다고 볼 수 없다. [84일 동일 시드 160행](app-effect-refresh-data/mega-rate-84.csv)

두 폭발 후보를 쓰면 일괄 감쇠에서 놓쳤던 터보 시드 2·5는 도달한다. 터보 시드 1은 59일에 원장이 처음 달라졌고, 현행 80일에 구매했지만 후보에서는 84일 내 놓쳤다. 그 시드의 84일 최고 레벨은 216→109, 누적 P log10은 66.411→37.337이다. 광고 시드 4도 현행 81.34일에서 미도달이 됐다. 월간은 도달 시드가 같지만 두 폭발 후보에서 그 4개 시드가 모두 늦었다.

**세 후보 모두 운영 적용을 보류한다.** 두 폭발 후보의 84일 누적 P 차이 중앙값은 터보에서도 사실상 0이다. 동시에 시드 하나의 29자리 손실이 있었으므로 중앙값으로 완충 효과를 판정하면 이 실패를 놓친다. 이번 변경은 아마좀 효과가 후기 진행을 떠받치는 경로를 확인했다. 다음에 검증할 설계는 아마좀을 빼도 플레이어가 직접 큰 연쇄를 만들어 후기 구매까지 갈 수 있는 별도 목표 보상이다. 보상 원금은 직전 아마좀 지급이 아닌 그 시점의 강화 비용으로 산정하는 방향이 적합하다. 이번에는 이 보상이나 운영 수치를 변경하지 않았다.

## 5. 재현

현재 비교의 시작점은 로컬 `ccr-balance-port` `d4471fe2532cf1312c3103ca022ca9e915330b90`이다. 코어 원본은 `core/src/main/kotlin/com/graviton94/notificationcleaner/core/Engine.kt` `swipe`의 아마좀 정산과 최근 수입 샘플, 같은 경로 `Rules.kt`의 실험값, 그리고 `InfiniteGrowthTest.kt`의 정산·복원 테스트다.

```sh
./gradlew --offline -p core test
./gradlew --offline -p tools/economy-sim installDist
export SIM_SCREEN_ONLY=1 SIM_LIVE_RULES=1
sim=tools/economy-sim/build/install/economy-sim/bin/economy-sim
out=/tmp/dnd-mega-rate-decay
mkdir -p "$out"
for rate in 1000 900 750 500 0; do
  SIM_RULES="megaRateFeedbackPermille=$rate" SIM_DECK_SCOPE_PAYMENTS_FROM=54 \
    "$sim" deck-scope-calibration "$out/rate-$rate.csv" 60 1 Spend30:4
done
for rate in 1000 750 500; do
  SIM_RULES="megaRateFeedbackPermille=$rate" "$sim" long-growth "$out/long-$rate" 84 8 all
done
SIM_RULES=megaRateFeedbackPermille=500,megaRateFeedbackFromBursts=2 \
  "$sim" long-growth "$out/long-multi" 84 8 all
python3 tools/economy-sim/app_effect_split_report.py "$out/paired.csv" \
  Off="$out/long-1000" Feedback500="$out/long-500" Feedback750="$out/long-750" Multi500="$out/long-multi"
cmp "$out/paired.csv" docs/balance/app-effect-refresh-data/mega-rate-84.csv
```

고정 덱은 다음 명령으로 재현한다. 첫 밀기의 지급과 복제 원금, 한 밀기에서 아마좀이 한 번 또는 두 번 터지는 경우는 코어 테스트에서도 확인한다.

```sh
opening=docs/balance/deck-scope-release-data/recovery-pilot/capture-Spend30-4-reset.json
late=docs/balance/prestige-carry-pilot-data/lv126-before-reset.json
for rate in 1000 900 750 500 0; do
  SIM_RULES="megaRateFeedbackPermille=$rate" \
    "$sim" app-effect-replay "$out/board-$rate.csv" "$opening" "$late"
done
SIM_RULES=megaRateFeedbackPermille=500,megaRateFeedbackFromBursts=2 \
  "$sim" app-effect-replay "$out/board-multi.csv" "$opening" "$late"
```

JVM 코어 테스트 275개가 통과했고 시뮬레이터 JAR를 컴파일했다. 84일 현행 대조는 같은 설정으로 저장된 시드 40개를 사용했다. 그중 터보 시드 4는 현행 동작으로 다시 실행해 일별 CSV와 이정표 CSV를 각각 바이트 단위로 대조했다. Android 빌드와 기기 검사는 이번 비교 범위에 없었다.
