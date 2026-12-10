# 쿠키크러쉬와 에어방앤방 단독 대조

## 1. 시험 설계

기준은 `ccr-balance-port` `a810fa3468e63f6788ddd47dfa7aa0b7c2cd4ca5`의 `docs/balance/app-effect-refresh.md` §2–4다. 그 비교의 여섯 효과를 독립 모드로 나눴다. `Jelly`는 쿠키크러쉬 판 배치, `Airbnb`는 에어방앤방 일일 보상, `Other`는 큐글·챗GTP·왔썹·틱특만 바꾼다. `Off`와 `All`은 각각 이전 현행과 이전 묶음이다. 각 계정의 시드·조작·구매 정책을 고정한다.

첫 단계에서는 처음 묶음 손실이 나온 시드 1·4의 다섯 프로필을 각 84일로 재생했다. 하루 4×15분, 화면에서 할 수 있는 행동만 쓴다. 두 단독 후보는 시드 2·3·5·6·7·8을 추가했다. 나머지 네 효과군과 과거 묶음은 원인 분리에 필요했던 첫 두 시드만 사용한다. Lv91·126 판 재생은 기존 저장과 30개의 동일 보충 시드를 다시 썼다.

앱을 산 사람의 비율과 달성일을 함께 본다. 84일 미구매는 미관측으로 남기고 도달일 평균에 84일을 대입하지 않는다. `first_different_day`는 보유 앱이나 행위를 추정한 값이 아니라 일별 원장의 첫 불일치다. 그 날부터 구매·환생 순서가 달라질 수 있어 뒤에 나타난 P 배율만 가지고 발동 효과의 직접 수익을 추정하지 않는다.

## 2. 같은 판에서는 후속 수를 확인했다

쿠키크러쉬 단독 `deck-slot-30` 결과가 기존 여섯 효과 묶음의 CSV와 바이트 단위로 같았다. 이 두 저장의 조작 덱에서는 쿠키크러쉬가 만든 결과였다는 뜻이다.

| 비교 | Lv91 | Lv126 |
|---|---:|---:|
| 실제 발동한 판, 현행 → 단독 | 18 → 30 / 30 | 18 → 7 / 30 |
| 대체 앱 대비 물리 폭발 중앙 차이, 현행 → 단독 | 0 → +3 | 0 → 0 |
| 물리 폭발 증가 / 동일 / 감소, 단독 | 15 / 2 / 13 | 2 / 28 / 0 |

판을 직접 읽는 선택지는 늘어났다. 효과가 나왔을 때 어느 줄을 밀어야 하는지 코어가 정답 줄과 짝 ID를 준다. 이 증가를 15분 전체의 연쇄 강도나 후기 슬롯 가치 증가로 일반화할 만한 표본은 아니다. [판 원자료 · 이전 묶음과 동일](app-effect-refresh-data/deck-slot-30.csv)

## 3. 터보 2/2 → 0/2의 원인 분리

| 84일 마지막 앱 도달일 | 현행 | 쿠키크러쉬 단독 | 에어방앤방 단독 | 나머지 네 종 | 여섯 종 묶음 |
|---|---:|---:|---:|---:|---:|
| 터보 시드 1 | 80.00 | 79.18 | 57.17 | 미도달 | 미도달 |
| 터보 시드 4 | 57.33 | 57.33 | 83.50 | 57.33 | 미도달 |

어느 단독 후보도 이전 묶음의 터보 0/2를 재현하지 않았다. 터보 시드 1은 ‘나머지 네 종’만 바꿔도 실패했다. 원장은 48일째 두 갈래가 최고 Lv85인 상태에서 처음 갈라졌다. 틱특이 열리는 Lv74 이후이며, 왔썹·큐글·챗GTP의 시작 레벨인 Lv116·120·124에 한 번도 닿기 전이다. 최초 차이는 틱특의 자기 줄 복제 변경에서 생겼다. 이후 구매·환생 순서까지 달라졌기 때문에 최종 손실을 복제 횟수와 직접 비례시키지는 않는다.

터보 시드 4는 에어방앤방 단독에서 **26.17일** 늦어졌지만 도달했다. 나머지 효과 단독 군은 각기 도달했으므로, 이 시드에서 묶음의 미도달은 단일 효과를 뺀 격리 시험만으로 더 잘게 배정할 수 없다.

## 4. 8시드 집계와 적용 결정

| 프로필 | 84일 마지막 앱, 현행 / 쿠키크러쉬 / 에어방앤방 | 6티어 짝별 날짜 차이 중앙, 쿠키크러쉬 / 에어방앤방 | 84일 누적 P 짝별 차이 중앙, 쿠키크러쉬 / 에어방앤방 (자리) |
|---|---:|---:|---:|
| 무과금 | 0 / 1 / 1 | 0.00 / +0.67일 | −0.14 / +0.41 |
| 광고 | 1 / 0 / 1 | 0.00 / +0.33일 | 0.00 / −0.57 |
| 월간 | 4 / 5 / 5 | 0.00 / 0.00일 | +0.13 / +2.51 |
| 터보 | 5 / 4 / 4 | 0.00 / +0.17일 | 0.00 / −1.31 |
| 울트라 | 6 / 7 / 7 | 0.00 / 0.00일 | +2.73 / +1.16 |

프로필마다 8판이다. 각 후보에서 터보는 원래 도달한 두 판을 잃고 한 판을 새로 얻었다. 시드 3은 두 후보에서 모두 미도달했다. 에어방앤방은 40/40에서 첫날부터 원장이 달라졌다. 초반 수익까지 바꾸는 데 비해 확인된 역할 개선은 일일 보너스의 곱셈 제거에 그쳤다. 이후에는 단독 지급을 유지하고 둘을 동시에 장착했을 때의 중첩만 별도 조정하는 편이 낫다.

5·6티어의 인접 과금 단계는 각 32쌍에서 역전·동률이 0이었다. 마지막 앱의 역전은 현행 6, 쿠키크러쉬 6, 에어방앤방 7쌍이었다. 양쪽 미도달은 각각 13, 12, 12쌍이다. 양쪽 미도달을 동률로 세지 않았다. 첫 동기화는 현행과 쿠키크러쉬에 역전이 없었고 에어방앤방에서 한 건 관찰됐다. 패스 선택과 지출 정책은 프로필 내에서 동일하게 했다.

**결정** 두 후보 모두 기본 규칙에 넣지 않는다. 쿠키크러쉬는 Lv91의 판 선택 효과를 살리되 다음 시안에서는 즉시 합체할 수가 없는 판을 먼저 겨냥한다. 후기 큐글맵스 덱과의 차이를 보며 조정한다. 틱특은 매 폭발의 25% 복제에서 ‘세 번째 이후 한 번’으로 바꾼 것이 첫 차이를 만들었다. 이후에는 이 복제 변화부터 독립적으로 다루는 게 우선이다. [140개 진행 원자료](app-effect-refresh-data/isolated-84.csv)

## 5. 재현

```sh
./gradlew --offline -p core test
./gradlew --offline -p tools/economy-sim installDist
export SIM_SCREEN_ONLY=1 SIM_LIVE_RULES=1
sim=tools/economy-sim/build/install/economy-sim/bin/economy-sim
out=/tmp/dnd-app-effect-isolation
mkdir -p "$out"
for mode in Off Jelly Airbnb Other All; do
  case "$mode" in
    Off|Jelly|Airbnb) seeds=1,2,3,4,5,6,7,8; count=8 ;;
    Other|All) seeds=1,4; count=2 ;;
  esac
  SIM_RULES="appEffectRefresh=$mode" \
    "$sim" long-growth "$out/$mode" 84 "$count" all 4 15 Best Synergy "$seeds"
done
python3 tools/economy-sim/app_effect_split_report.py "$out/paired.csv" \
  Off="$out/Off" Jelly="$out/Jelly" Airbnb="$out/Airbnb" Other="$out/Other" All="$out/All"
SIM_RULES=appEffectRefresh=Jelly \
  "$sim" app-effect-slot-replay "$out/jelly-deck.csv" 30 \
  docs/balance/deck-scope-release-data/recovery-pilot/capture-Spend30-4-reset.json \
  docs/balance/prestige-carry-pilot-data/lv126-before-reset.json
cmp "$out/paired.csv" docs/balance/app-effect-refresh-data/isolated-84.csv
cmp "$out/jelly-deck.csv" docs/balance/app-effect-refresh-data/deck-slot-30.csv
```

원본 경로는 `core/src/main/kotlin/com/graviton94/notificationcleaner/core/Rules.kt`의 `AppEffectPilot`과 `Engine.kt`의 `swipe`다. 구형 시뮬 명령의 `appEffectRefresh=true/false`는 `All/Off`와 같다. `app_effect_split_report.py`는 표본을 `프로필 + 시드`로 매칭한다. 기본 코어와 v2·일일 도전의 효과 적용은 기존과 동일하고, 저장이나 화면 필드 계약은 변경하지 않았다.

코어 테스트 267개가 통과했다. 변경 전 `Off`·`All`을 사용한 터보 시드 4의 84일 일별 CSV와 현재 분리 모드에서 다시 낸 결과가 모두 바이트 단위로 일치했다. 나머지 기존 두 시드 원장은 §1의 검사에서 재사용했다.
