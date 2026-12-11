# 쿠키크러쉬가 막힌 판에 다음 수를 만드는 경우

## 1. 효과와 판정

기준은 `ccr-balance-port` `d805bd5f213f40eee901fd16557d0bfb9dfc6166`의 `docs/balance/app-effect-isolation.md` §2·§4다. 현행은 쿠키크러쉬가 첫 폭발일 때 이웃 게임 앱의 수량을 하나 늘린다. 이전 `Jelly` 후보는 쿠키크러쉬가 한 번이라도 터진 밀기 뒤에 다음 수를 만들었다. Lv91에서는 폭발 차이 중앙 +3, Lv126에서는 30판 중 2판에서만 개선됐다.

`JellyRescue`는 현행 폭발 효과를 보존하면서 막힌 판에만 다음 수를 추가한다. 쿠키크러쉬가 덱에 있고 일반 알림이나 스팸을 밀었을 때 아래 조건을 모두 요구한다.

- 밀기 전후 모두 한 번에 폭발을 만들 수 있는 줄이 없고, 방금 밀기에도 물리 폭발이 없다.
- 전화를 처리하는 중이거나 피버 중이면 기다린다. 지금 남은 배터리나 무료 밀기로 한 수를 더 낼 수 있어야 한다.
- 판에 있는 게임 앱 옆, 한 줄 건너편의 일반 앱 알림 하나만 같은 게임 앱으로 바꾼다. 쿠키크러쉬 자신도 짝의 한쪽이 될 수 있다. 큐글맵스·다른 게임 앱·이벤트·스팸은 바꿀 대상으로 삼지 않는다. 서로 붙은 합체나 기존에 가능한 합체 수를 없애는 배치는 건너뛴다.

이번 밀기의 P, 배터리, 난수, 줄 수, 기존 ID는 그대로다. 안내된 줄을 실제로 밀어야 폭발한다. v3 본편 파일럿으로 구현했다. JavaScript, UI, 저장 형식 변경은 없다. [기존 후속 수 계약](api-changes.md#앱-효과-후속-수-파일럿)

## 2. 같은 저장에서 15분씩 재생

Lv91·126 저장에서 쿠키크러쉬가 든 조작 덱을 고른 뒤 각 비교의 앱과 배치를 고정했다. 큐글맵스가 있는 Lv126은 같은 자리만 정적 수입 견적이 가장 높은 미장착 앱으로 바꾼 덱도 비교했다. 저장·덱·입력별 시드 30개, 각 15분 세션이다. 숙련 입력은 엔진에서 예상 폭발이 가장 많은 줄을 고른다. 서툰 입력은 기존 시뮬처럼 4번 중 평균 3번 일반·와일드 줄을 무작위로 고른다. 두 정책 모두 안내가 떴다고 지정된 줄을 강제로 밀지는 않는다.

`no_immediate_burst_swipes`는 입력 직전 판에 끼인 줄을 하나 밀어 물리 폭발을 만들 수 없는 경우다. 전화가 떠 있는 판은 이 수에서 뺀다. `hinted_pairs_burst`는 실제 다음 밀기가 안내한 두 줄을 합쳐 그 줄이 터졌을 때만 센다.

## 3. 판을 바꾸는 후보의 적용 판정

| 30회 재생 | 바로 터뜨릴 수가 없는 입력, 현행 / 이전 / 새 후보 | 안내 후 실제 폭발, 이전 / 새 후보 |
|---|---:|---:|
| Lv91 숙련 | 99 / 39 / 68 | 46 / 13 |
| Lv91 서툰 입력 | 67 / 52 / 52 | 9 / 1 |
| Lv126 숙련 · 큐글맵스 | 9 / 9 / 9 | 5 / 0 |
| Lv126 서툰 입력 · 큐글맵스 | 20 / 19 / 21 | 7 / 0 |
| Lv126 숙련 · 큐글맵스 없이 | 12 / 13 / 12 | 2 / 0 |
| Lv126 서툰 입력 · 큐글맵스 없이 | 12 / 12 / 12 | 6 / 0 |

Lv91 숙련에서 새로 내준 수 13개는 모두 실제로 터졌다. Lv91 서툰 입력에서는 현행의 무폭발 밀기 969회 중 즉시 폭발 수가 처음부터 없던 입력은 67회였다. Lv126 숙련은 큐글맵스를 빼도 막힌 입력이 2,620회 중 12회다. 후기 덱에서 막힌 판을 고쳐 주는 것만으로 한 자리의 실익을 만들기는 어렵다.

같은 8시드의 84일 비교에서 마지막 앱 도달은 무과금 0→0, 광고 1→1, 월간 4→2, 터보 5→2, 울트라 6→6이었다. 5·6티어의 인접 단계 32쌍에서는 역전·동률이 없었다. **판을 바꾸는 후보는 운영에 넣지 않는다.** 안내가 P를 직접 지급하지 않아도 다음 보드와 연쇄가 달라지면 장기 구매 순서가 바뀐다. [84일 원자료](app-effect-refresh-data/jelly-rescue-84.csv)

## 4. 기존 연쇄 수를 읽어 주는 검수 후보

`JellyGuide`는 쿠키크러쉬 장착 중 물리 폭발을 만든 뒤 두 번 연속 폭발을 놓쳤을 때, 현재 판에 이미 있는 게임 앱 관련 폭발 수를 한 번 알려 준다. 이번 판에서 게임 앱 짝이 없거나 피버·전화 처리·배터리 소진 중이면 안내가 나오지 않는다. 코어는 `appSetup`에 `nextId`와 `matchIds`만 붙인다. 줄, 난수, 점수, 배터리에는 영향이 없다. 같은 수를 계속 띄우지 않고, 플레이어가 다음 입력을 고른다.

| 서툰 입력, 30회 재생 | 안내를 실제로 따라간 경우의 성공 / 안내 | 현행 → 따라간 경우, 무폭발 밀기 비율 | 현행 → 따라간 경우, 총 물리 폭발 |
|---|---:|---:|---:|
| Lv91 | 67 / 67 | 49.8% → 47.6% | 2,826 → 2,977 |
| Lv126 · 큐글맵스 | 52 / 52 | 37.4% → 36.2% | 6,211 → 6,792 |
| Lv126 · 큐글맵스 없이 | 46 / 46 | 37.3% → 36.6% | 5,444 → 5,517 |

표의 안내는 모든 유효 힌트를 바로 따라가는 비교군이다. 실제 유저의 선택률은 아직 모른다. 기존 서툰 입력 정책 그대로라면 세 그룹에서 우연히 맞는 줄을 민 횟수는 각각 12/73, 11/47, 13/48이었다. 효과가 안내에서 끝나면 기존 입력 결과와 같다. 터보 시드 1·4에서 힌트를 고르는 행동을 추가하지 않은 84일 CSV는 기존 코어와 바이트 단위로 같았다. [15분 원자료](app-effect-refresh-data/jelly-rescue-15m.csv)

**판정** 수입 변경 없이 연쇄 사용성을 검수할 후보는 `JellyGuide`다. 화면에서는 정답 줄과 짝을 한 번만 표시하고 다음 입력 또는 판 변경에서 없앤다. 실행 중인 온보딩·대화·시트가 우선이다. 확인할 지표는 노출 후 그 줄을 민 비율과 노출을 따라 실제 폭발이 난 비율이다. 실사용에서 안내를 따르는 빈도가 나오면 그 행동을 장기 시뮬의 플레이어 모델에 넣어 진행을 확인한다. 출시에 적용할 수치는 여기서 바꾸지 않았다.

## 5. 재현과 화면 인계

로컬 `ccr-balance-port`의 개발 시작점은 `76b89ce55bfff1d1d04339ee6b6980c2fff7eb68`이다. 당시 화면 원본은 `ccr-9efafd3c-bh5fdz` `07f97fd528dbef2f10f1eeab33518f46f891c8d1`, `docs/status/screen.md` 「12/11 동기화 응답 유실 확인」이다.

```sh
./gradlew --offline -p core test
./gradlew --offline -p tools/economy-sim installDist
export SIM_SCREEN_ONLY=1 SIM_LIVE_RULES=1
out=/tmp/dnd-jelly-rescue
sim=tools/economy-sim/build/install/economy-sim/bin/economy-sim
mkdir -p "$out"
"$sim" jelly-rescue-replay "$out/replay.csv" 30 \
  docs/balance/deck-scope-release-data/recovery-pilot/capture-Spend30-4-reset.json \
  docs/balance/prestige-carry-pilot-data/lv126-before-reset.json
for mode in Off JellyRescue; do
  SIM_RULES="appEffectRefresh=$mode" "$sim" long-growth "$out/$mode" 84 8 all
done
python3 tools/economy-sim/app_effect_split_report.py "$out/paired.csv" \
  Off="$out/Off" JellyRescue="$out/JellyRescue"
SIM_RULES=appEffectRefresh=JellyGuide "$sim" long-growth "$out/guide" 84 2 Spend30 4 15 Best Synergy 1,4
cmp "$out/replay.csv" docs/balance/app-effect-refresh-data/jelly-rescue-15m.csv
cmp "$out/paired.csv" docs/balance/app-effect-refresh-data/jelly-rescue-84.csv
for seed in 1 4; do cmp "$out/guide/Spend30-$seed.daily.csv" "$out/Off/Spend30-$seed.daily.csv"; done
```

코어 테스트 273개 통과. `AppEffectRefreshTest.kt`에서 기존 수와 보호된 줄 보존, cue의 실제 후속 폭발, 판·점수·난수 보존, v2·일일 도전 제외를 확인했다. 인계용 JVM fixture는 6번 줄을 밀었을 때 2번 줄과 `[1,3]` 짝을 알려 주며, 실제 2번 밀기에 `merged`·`burst`가 나온다. 로컬 HTTP에서 검증했다. [필드와 예시](api-changes.md#앱-효과-후속-수-파일럿)

## 6. 일부 안내를 따르는 84일 비교

안내를 따르는 확률을 0%, 25%, 50%로 두고 서툰 입력 5프로필을 시드 1·4로 비교한다. 하루 4×15분, 같은 덱 선택·지출·환생 판단을 쓴다. 0%에도 안내는 생성돼 노출 기회를 셀 수 있다. 원래 입력은 매번 같은 방식으로 계산하고, 다음 입력 직전에 안내와 짝이 여전히 유효할 때만 별도 난수로 다음 수를 대체한다. 다음 입력이나 세션 종료에서 안내는 사라진다.

`offered`는 코어가 보낸 안내다. `followed`는 시뮬레이터의 확률 선택으로 해당 줄을 민 건이고, `pair_burst`는 그 입력으로 안내된 두 줄이 합쳐져 실제로 터진 건이다. 화면에서 다른 시트나 연출에 가려지면 진짜 노출 수는 줄어들 수 있다. 사용자의 선택률을 이 시뮬만으로 추정할 수 없다.

| 안내 선택 확률 | 안내 / 따라 밀기 / 실제 폭발 | 터보 마지막 앱 | 울트라 마지막 앱 | 마지막 앱 인접 역전 |
|---|---:|---:|---:|---:|
| 0% | 782 / 0 / 0 | 0/2 | 1/2 | 0/8 |
| 25% | 718 / 175 / 175 | 1/2 | 0/2 | 1/8 |
| 50% | 700 / 337 / 337 | 0/2 | 2/2 | 0/8 |

세 갈래 모두 무과금·광고·월간은 마지막 앱 미도달이었다. 5·6티어는 각 8쌍에서 역전·동률이 없었다. 터보 시드 4와 울트라 시드 1의 구매 경로가 선택률에 따라 반대로 움직였다. 자주 따라가면 언제나 빨라진다는 근거는 없다. 단서가 가리킨 줄은 실제로 모두 터졌으므로 화면 검수는 이 선택 구조에 집중한다. 출시 경제를 판정할 때는 실측 선택률과 숙련도가 다른 더 큰 표본이 필요하다. [84일 원자료](app-effect-refresh-data/jelly-guide-follow-84.csv) · [노출·선택·폭발 원자료](app-effect-refresh-data/jelly-guide-follow-exposure.csv)

```sh
export SIM_SCREEN_ONLY=1 SIM_LIVE_RULES=1 SIM_RULES=appEffectRefresh=JellyGuide
out=/tmp/dnd-jelly-guide-follow
sim=tools/economy-sim/build/install/economy-sim/bin/economy-sim
for rate in 0 25 50; do
  SIM_JELLY_GUIDE_FOLLOW_PERCENT="$rate" "$sim" long-growth "$out/$rate" 84 2 all 4 15 Novice Synergy 1,4
done
python3 tools/economy-sim/app_effect_split_report.py "$out/paired.csv" \
  Off="$out/0" Follow25="$out/25" Follow50="$out/50"
cmp "$out/paired.csv" docs/balance/app-effect-refresh-data/jelly-guide-follow-84.csv
```

이 CSV의 `Off`는 안내를 무시하는 0% 행동 정책이다. 각 계정의 원래 노출·선택 수는 `<profile>-<seed>.jelly-guide.csv`에 들어간다.

## 7. 화면 검수 인수와 선택률 기준

화면 원본은 `ccr-9efafd3c-bh5fdz` `d8b42f9a2eff2589c57ca47f73371fadc1d14599`의 `docs/status/screen.md` 「12/11 쿠키크러쉬 기존 연쇄 수 안내」다. `tools/game-page/jellytest.js`의 follow·other·sheet·reduce와 `dndtest` 통과를 인수했다. 6번을 밀면 `[1,3]`을 표시하고, 그 사이 2번을 밀었을 때 `merged`·`burst`가 이어지는 것은 `0446ec30` 인계 ZIP의 HTTP 기록과 일치한다. 두 끝만 강조하고 가운데 줄은 플레이어가 찾는 화면 결정을 수용한다.

비공개 검수에서 `source=game_jelly`로 세 수치를 구한다. 첫째, 보임 대비 추천 줄 선택률은 `app_cue_result.followed=1 / app_cue_shown`이다. 둘째, 추천 줄을 민 경우의 실제 폭발률은 `app_cue_result(followed=1, burst=1) / app_cue_result(followed=1)`이다. 셋째, 다음 입력까지 관측된 비율은 `app_cue_result / app_cue_shown`이다. 각각 같은 검수 코호트·기간의 이벤트 수로 집계한다. 시트나 종료로 결과가 없는 노출은 첫 지표의 분모에만 남고, 선택 뒤 실제 효과를 계산하는 두 번째 지표에는 들어가지 않는다. Android의 분석 브리지는 불리언을 정수 0·1로 보낸다.

장기 시뮬과 폭발률을 직접 대조하기 전, `noteAppCue()`의 `burst` 판정을 `matchIds` 두 ID의 `merged`와 그 합체가 남긴 `into.id`의 `burst`로 묶도록 요청했다. `d8b42f9`는 지정 세 ID 중 합체·폭발이 각각 있었는지를 셌다. 제공 fixture의 합격은 그대로이고, 여러 쌍이 한 번에 터질 때도 코어와 같은 조건으로 세기 위한 변경이다. 화면을 출시 기본값으로 활성화하는 결정은 실제 선택률을 확인한 뒤 한다.

후속 정밀화는 `ccr-9efafd3c-bh5fdz` `137a405840c9a7ca864eed9d124949016eb35a1b`에 들어갔다. `docs/status/screen.md` 「12/11 쿠키크러쉬 안내 burst 기록을 코어 기준으로」의 실제 밀기·다중 연쇄 사례 8종 통과를 인수했다. `followed=1, burst=1`인 응답만 추천 줄을 따라 폭발한 경우로 집계한다.
