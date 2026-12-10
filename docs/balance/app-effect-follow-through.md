# 틱특 복제와 일일 보상 중첩 재검증

## 1. 바꾼 규칙과 검증 범위

기준은 `ccr-balance-port` `d805bd5f213f40eee901fd16557d0bfb9dfc6166`의 `docs/balance/app-effect-isolation.md` §3–4다. 84일 동안 하루 4회 × 15분, 같은 화면 행동과 같은 보충 시드를 사용한다.

| 실험 모드 | 바뀌는 규칙 | 비교 범위 |
|---|---|---|
| `Dance` | 틱특이 터질 때마다 25%로 복제하던 현행에서, 이번 밀기의 세 번째 물리 폭발 이후 틱특이 터지면 한 번 복제하는 후보만 적용 | 터보·울트라, 각 8시드 |
| `AdditiveDaily` | 모모모의 +200%와 에어방앤방의 +400%를 같은 밀기에서 더한다. 단독 ×3·×5를 유지하고 당일 같은 밀기에서 함께 발동할 때만 ×15 → ×7 | 무과금·광고·월간·터보·울트라, 각각 8시드 |
| `DailyCarry` | 합산 규칙과 함께 두 앱의 당일 사용 기록을 공장 초기화·동기화 뒤에도 보존 | 다섯 프로필, 시드 1–4 |

두 일일 보상의 사용 기록은 각 앱의 UTC 날짜에 남는다. 이미 한쪽을 썼다면 남은 한쪽만 지급한다. 현행은 두 환생에서 시작판을 만들 때 이 기록을 지우므로, 같은 날 앱을 다시 사서 장착하면 한 번 더 받을 수 있다. `DailyCarry`는 두 앱의 날짜만 보존한다. 저장 스키마를 추가하지 않고, 날씨의 회차 리셋 동작은 건드리지 않는다. 시뮬 원장은 모모모만, 에어방앤방만, 한 밀기에서 두 보상을 함께 받은 횟수를 구분한다.

세 모드는 v3 본편 파일럿이다. `All`은 기존 6종 묶음 재현용이다. 신규 모드는 `All`에 더하지 않는다.

## 2. 틱특에서 진행이 갈라지는 이유

터보 시드 1은 현행에서 **80.00일**에 마지막 앱을 샀고, 틱특만 변경하면 **84일 내 미구매**다. 앞선 `Other` 그룹의 실패를 그대로 재현했다. 시드 4는 현행과 틱특 단독 모두 **57.33일**이다. 기존 25% 복제에는 첫 번째·두 번째 자기 폭발도 기회가 있다. 세 번째 이후로 제한하면 짧은 연쇄에서 새 줄을 받을 기회가 사라지므로, 늦은 연쇄의 확정 발동을 추가해도 같은 보드 공급을 유지할 수 없다. 이 후보는 해당 앱이 열리는 중간 구간에서 연쇄가 만들어지는 순서까지 바꾼다.

8시드로 확대하면 터보의 84일 도달은 **5/8 → 2/8**이었다. 새 미도달은 시드 1·3·5에 몰렸다. 울트라는 **6/8 → 8/8**이었다. 두 그룹의 5·6티어 도달일은 모두 기존과 일치했다. 긴 연쇄에서만 복제하는 안은 이 중간 과금 단계의 판 진행을 충분히 보존하지 못했다. **현행 25% 복제 유지**로 판정한다.

## 3. 일일 보상 합산과 환생 후 날짜 보존

| 프로필 | 마지막 앱 84일 도달, 현행 → 합산만 (8시드) | 마지막 앱 84일 도달, 현행 → 합산+날짜 보존 (4시드) |
|---|---:|---:|
| 무과금 | 0 → 0 | 0 → 0 |
| 광고 | 1 → 3 | 1 → 1 |
| 월간 | 4 → 4 | 2 → 3 |
| 터보 | 5 → 5 | 4 → 3 |
| 울트라 | 6 → 6 | 3 → 4 |

합산만 켰을 때 같은 밀기에서 두 보상이 함께 발동한 표본은 **15/40계정, 39회**다. 터보와 울트라는 각각 8개 계정 중 1개에서 한 번씩 관찰됐다. 터보 8시드의 도달 여부와 도달일은 현행과 동일하다. 울트라 시드 1은 7일째 기록이 갈렸고 마지막 앱이 **57.01 → 78.50일**로 21.50일 늦었다. 5·6티어 인접 과금 순서 역전·동률은 각 0/32였으나 마지막 앱의 인접 역전은 **6 → 8/32**였다. 그중 일부는 광고 프로필의 새 도달로 생겼으므로 유료 계정의 도달 여부와 완료 날짜를 같이 판정했다.

UTC 기록 보존은 두 환생과 저장 복원 뒤 당일 재발동을 막고 다음 날 다시 적용한다. 소표본에서 터보 시드 1의 도달을 잃었다. **두 규칙 모두 파일럿으로 유지한다.** 현행 표시 문구는 두 앱 모두 ‘회차마다 UTC 하루 1회’로 고쳤다. 이렇게 하면 화면에서 현재 지급 규칙을 사실대로 설명할 수 있다. [진행 원자료](app-effect-refresh-data/follow-through-84.csv) · [발동 원자료](app-effect-refresh-data/follow-through-exposure.csv)

## 4. 재현

```sh
./gradlew --offline -p core test
./gradlew --offline -p tools/economy-sim installDist
export SIM_SCREEN_ONLY=1 SIM_LIVE_RULES=1
out=/tmp/dnd-app-effect-follow-through
sim=tools/economy-sim/build/install/economy-sim/bin/economy-sim
mkdir -p "$out"
SIM_RULES=appEffectRefresh=Off "$sim" long-growth "$out/Off" 84 8 all
SIM_RULES=appEffectRefresh=Dance "$sim" long-growth "$out/Dance" 84 8 Spend30,Spend100
SIM_DAILY_APP_EFFECTS=1 SIM_RULES=appEffectRefresh=AdditiveDaily "$sim" long-growth "$out/AdditiveDaily" 84 8 all
SIM_DAILY_APP_EFFECTS=1 SIM_RULES=appEffectRefresh=DailyCarry "$sim" long-growth "$out/DailyCarry" 84 4 all
python3 tools/economy-sim/app_effect_split_report.py "$out/paired.csv" \
  Off="$out/Off" Dance="$out/Dance" AdditiveDaily="$out/AdditiveDaily" DailyCarry="$out/DailyCarry"
cmp "$out/paired.csv" docs/balance/app-effect-refresh-data/follow-through-84.csv
{
  printf 'arm,profile,seed,momo_only,airbnb_only,same_swipe\n'
  for mode in AdditiveDaily DailyCarry; do
    for file in "$out/$mode"/*.daily-app-effects.csv; do tail -n 1 "$file" | sed "s/^/$mode,/"; done
  done
} > "$out/exposure.csv"
cmp "$out/exposure.csv" docs/balance/app-effect-refresh-data/follow-through-exposure.csv
```

`SIM_DAILY_APP_EFFECTS=1`은 계정별 `<profile>-<seed>.daily-app-effects.csv`를 추가한다. `same_swipe`는 두 앱의 일일 기록이 한 밀기에서 함께 갱신된 횟수다. 후보군의 누적 지급에는 귀속된 환생·상점 경로 변화도 들어가므로, 숫자를 발동 한 건의 가치로 해석하지 않는다.

코어 테스트 269개 통과. 단독 배율·중첩 계산, 기존 묶음과 틱특 발동의 일치, 날짜 이관과 다음 UTC 날짜 발동, v2·일일 도전에서 실험 모드가 적용되지 않는지를 검증했다.
