# 미르 첫 사용자 흐름 v3

첫 플레이 개정에서 시작 순서·명찰·대사·알림 권한 흐름을 갱신했다. 이 문서의 §1은 이전 판의 기록이다. 첫 밀기·후속 표시의 검증 근거는 §2–3에 있다. [개정 정본](onboarding-first-play.md)

## 1. 대사와 강조 위치

위에서 아래로 재생한다. 첫 레벨업·첫 해금은 둘 중 하나를 골라 같은 안내에서 마무리로 이어 간다. 해금이 하나라도 있으면 해금 대사를 쓰고 실제 이름은 카드에 보여 준다. 레벨과 해금이 같이 바뀌면 카드 한 장에 함께 담는다.

| 순서 | 키 | 한국어 | English | 그림 | 위치 | 강조 ID |
|---|---|---|---|---|---|---|
| 인사 | `onb_greet` | 안녕, 저는 미르예요! | Hi, I'm Miru! | `f11` | 우 | — |
| 세계관 | `onb_world` | 폰 속 알림이 잔뜩 쌓였어요! | Alerts are piling up in here! | `f12` | 중 | — |
| 상단 P | `onb_hud_points` | 알림을 치우면 P가 쌓여요. | Clearing alerts earns P. | `f13` | 중 | `hud` |
| 상단 레벨 | `onb_hud_level` | P를 벌면 레벨이 올라요. | Earning P levels you up. | `f13` | 중 | `hud` |
| 상단 배터리 | `onb_hud_battery` | 밀려면 배터리가 필요해요. | Swipes use your battery. | `f14` | 좌 | `hud` |
| 알림 판 | `onb_board` | 같은 알림끼리 만나면 터져요! | Matching alerts pop! | `f12` | 중 | `board` |
| 다음 행동 | `onb_next` | 다음 할 일은 여기서 봐요. | See what to do next here. | `f14` | 좌 | `next` |
| 메뉴 | `onb_dock_menu` | 다른 기능은 메뉴에 모여요. | Find more in the menu. | `f14` | 좌 | `dock-menu` |
| 앱 상점 | `onb_dock_shop` | 새 앱은 상점에서 만나요. | Find new apps in the shop. | `f12` | 중 | `dock-shop` |
| 강화 | `onb_dock_upgrade` | 여기서 앱을 더 키워요. | Grow your apps here. | `f13` | 중 | `dock-upgrade` |
| 덱 | `onb_dock_deck` | 덱에서 나올 앱을 골라요. | Pick which apps show up. | `f12` | 중 | `dock-deck` |
| 보상 | `onb_dock_reward` | 보상은 여기로 모여요. | Your rewards go here. | `f14` | 좌 | `dock-reward` |
| 직접 밀기 | `onb_swipe` | 반짝이는 줄을 밀어 봐요! | Swipe the glowing row! | `f15` | 중 | `board` |
| 칭찬 | `onb_praise` | 우와, 알림이 팡 터졌어요! | Whoa, you made them pop! | `f23` | 중 | `board` |
| 플레이 전환 | `onb_handoff` | 잘했어요, 계속 밀어 봐요! | Nice work, keep swiping! | `f26` | 우 | — |
| 첫 레벨업 | `onb_first_level` | 벌써 레벨이 올랐어요! | You leveled up already! | `f24` | 중 | `hud` |
| 첫 해금 | `onb_first_unlock` | 새로 열린 걸 같이 봐요! | Let's see what's unlocked! | `f22` | 중 | — |
| 마무리 | `onb_return` | 새 기능이 열리면 알려 줄게요! | I'll tell you what opens next! | `f26` | 우 | — |

표의 F 컷은 원안이다. 12/4 검수 반영 뒤 HUD·판 설명, 도크와 버튼 강조, 직접 밀기, 칭찬은 각각 지정된 SD가 대화 상자 밖에 선다. 인사·세계관·전환·후속 대화에서 화면 가운데 전신을 사용한다. [화면 검수 위치](../../qa/title-v3-review-fixes.md#2-검수-위치)

HUD는 같은 `hud` 영역을 유지하면서 P·레벨·배터리를 순서대로 설명한다. 화면에 세부 강조를 만들 수 있으면 현재 문장의 표시만 밝힌다. 도크는 안내 중 위치를 보여 주고, 버튼 사용은 밀기와 칭찬 뒤에 풀어 준다. 스와이프 안내가 열리면 대사 상자가 입력을 가로채지 않게 하고 `hint().id` 행을 강조한다. 안내 대상 밖을 밀거나 요청이 거절되면 같은 안내를 유지한다. 대사 상자의 다음 버튼으로 이 단계를 통과할 수 없다.

## 2. 기존 키와 첫 조작 계약

- `alli_world_*`는 기존 화면 호환을 위해 보존한다. v3 시작 순서는 앞의 인사와 세계관 두 페이지를 사용한다.
- `alli_tutorial_swipe`는 `ftue:swipe`, `alli_tutorial_chain`은 `ftue:chain`으로 들어온다. 성공 결과의 `ok`와 `telemetryEvent.firstSwipe`를 확인하고 폭발 연출을 마친 뒤 칭찬한다. `ftue:goal`은 앞서 소개한 다음 행동 버튼을 갱신할 때 쓴다.
- `ftue:buy`, `ftue:upgrade`, `ftue:offline`는 해당 시트 또는 복귀 카드의 안내와 합친다. `alli_tutorial_done`의 새 분기는 `ftue:handoff`다. 코어 수령 시각은 기존 플레이 지표에서 오므로, v3 플레이 전환은 `onb_handoff`를 마친 화면이 기록한다.
- 첫 밀기부터 도착한 `levelUp`을 모아 `from`, `to`, `unlocks[].nameKey`로 카드 내용을 만든다. 전환 뒤 조작 가능 시간이 60초가 되고 실제 상승 또는 해금을 받았을 때 후속 대화를 한 번 보여 준다. 60초까지 모인 상승과 해금은 한 장으로 합친다. 백그라운드·연출·대화 중에는 조작 시계를 멈추고, 재실행하면 남은 시간·모아 둔 카드·안내 완료 상태를 기기에서 이어 쓴다. 첫 밀기 성공 직후 재실행하더라도 저장된 성공 상태에서 칭찬이나 전환으로 이어 간다.
- 시작 대화와 한 번의 후속 대화는 첫 10분 전신 3장에 포함하지 않는다. 후속 대화가 끝나면 공유 60초 간격을 적용한다. 첫 후속 안내 전에는 일반 전신 큐를 재생하지 않는다. v3 첫 실행은 새 플레이에만 적용한다.

```json
{"ok":true,"telemetryEvent":{"firstSwipe":true,"physical":1},
 "alliScenes":[{"key":"alli_tutorial_swipe","id":"alli_tutorial_swipe","tier":"merged","mergeInto":"ftue:swipe"}],
 "levelUp":{"from":1,"to":5,"unlocks":[],"rewards":[],"source":"swipe"}}
```

위 JSON은 필드를 설명하는 축약 예시다. 화면은 실제 응답의 이름 키와 레벨을 사용한다.

## 3. 코어 검증

첫 판은 시드에 상관없이 같은 일곱 줄이며, `hint()`는 메모 두 줄 사이의 날씨 줄(행 ID 4)을 고른다. 그 줄을 밀면 메모가 닿아 첫 폭발이 일어난다. 난수는 그 뒤 보충에 쓰이므로 연쇄 길이는 달라질 수 있다. 신규 테스트는 시드 0~63 모두에서 요청 성공·양수 P·실제 폭발 비트를 확인했다. 화면에서 안내 행만 입력을 받게 하면 이 결과를 첫 조작에 쓸 수 있다.

| 프로필 | 안내 밀기 성공 | 폭발 수 · P 범위 | 첫 레벨업 / 첫 해금 | 전환 뒤 다음 레벨업 / 다음 해금 | 안내 표시 |
|---|---:|---:|---:|---:|---:|
| 무과금 | 8/8 | 1~3 · 209~629 P | 즉시 / 즉시 | 4.5초 / 4.5초 | 60초 |
| 광고 | 8/8 | 1~3 · 209~629 P | 즉시 / 즉시 | 4.5초 / 4.5초 | 60초 |
| 월간 | 8/8 | 1~3 · 376~1,132 P | 즉시 / 즉시 | 4.5초 / 4.5초 | 60초 |
| 터보 | 8/8 | 1~3 · 376~1,132 P | 즉시 / 즉시 | 4.5초 / 4.5초 | 60초 |
| 울트라 | 8/8 | 1~3 · 376~1,132 P | 즉시 / 즉시 | 4.5초 / 4.5초 | 60초 |

**판정.** 레벨 상승 자체를 1~3분에 처음 주는 조건에는 미달한다. 첫 밀기의 성장 보상은 즉시 들어온다. 후속 안내를 1~3분에 보여 주는 조건은 40/40 충족했다. 다음 실제 행동은 이 재생에서 4.5초 간격이므로, 이 값은 이용자 실측을 대신하지 않는다.

5프로필 × 8시드의 첫 1시간 연속 재생과 15분씩 네 번 접속한 재생 모두에서 첫 10분 일반 전신은 판당 2장(이벤트 카드·피버), 10분 대기열은 0장이었다. 첫 후속 안내는 이 2장과 별도로 한 번 표시했다. 일반 전신·전용 레벨업·후속 안내 사이 최단 간격은 60초였다. 화면 연결 전이므로 시뮬레이션 결과로 판정한다. [행동별 원자료](../../balance/closed-test-opening-data/onboarding-v3.csv) · [대기열 원자료](../../balance/closed-test-opening-data/onboarding-v3-pace.csv)

```bash
./gradlew -p tools/economy-sim installDist
SIM_LIVE_RULES=1 SIM_SCREEN_ONLY=1 tools/economy-sim/build/install/economy-sim/bin/economy-sim opening-presentation /tmp/dnd-miru.csv 8
```

## 4. 화면 인계와 발주

- 구매 감사는 완료 카드 곁에서 `alli_purchase_thanks` 한 줄과 `d12`를 사용한다. `f52`는 초기화 시트를 처음 열 때 조작 설명에 쓰고 `alli_unlock_reset`은 SD `g05`로 남긴다.
- `f51`은 시즌 시작의 전신 컷으로 제안한다. 한정 꾸미기를 소개하는 기존 `alli_season_start` 한 장에 연결한다. 그림만 보고 실제 조각을 받았다고 오해하지 않도록 시즌 카드의 행동은 꾸미기 구경으로 연결한다.
- 도크 대기 `g11`·졸기 `g12`와 빈 화면 `g02`·`g09`·`g01`은 화면 정책이다. 코어가 여기에 별도 장면을 예약하지 않는다.
- [꾸미기 발주 목록](../../balance/season-cosmetics-catalog-draft.md#5-썸네일과-미리-보기-발주)

## 5. 원본

- `ccr-9efafd3c-bh5fdz`의 `c3071f9`, `docs/status/screen.md` 「12/4 lead 778fe0b·2ee3c63 인계 반영」, `tools/game-page/game.tpl.html`의 `lvBig`·`vnTry`. [기존 표시 규칙](../../status/screen.md)
- 같은 브랜치의 `81ecdaf`, `docs/design/mascot/sticker-sprites.md` §G와 `docs/design/mascot/persona.md` 「스탠딩 일러스트 F0~F4」 그림표. [SD 그림](sticker-sprites.md) · [전신 그림](persona.md)
- `ccr-balance-port`의 `c7cee08`, `docs/balance/miru-scene-triggers.md` §4~5. [장면 분류 원본](../../balance/miru-scene-triggers.md#4-표시-분류)

## 6. 화면 구현과 검수 위치

- `/index.html?notitle&noattend`에서 새 게임으로 전체 흐름을 확인한다. 제목을 포함해 실제와 같이 보려면 플래그 없이 연다.
- `?onb=swipe`, `?onb=next`, `?onb=progress`로 각 화면을 검수한다. 화면 키의 `onb_` 접두어를 그대로 붙여도 된다. 브라우저 전용이며, 단계 점프는 기기의 온보딩 세이브를 덮지 않는다. `?noftue`가 있으면 전부 생략한다. `?novn`은 일반 전신 대사를 막으며 새 게임 안내와 기존 레벨업 카드에는 영향을 주지 않는다.
- `window.__onb()`는 `step`, `locked`, `rowId`, `leftMs`를 돌려준다. 첫 밀기 연출 중에는 `swipe_animating`, 정상 플레이는 대기 중 `wait`, 첫 후속 카드에서는 `progress`, 끝나면 `done`이다.
- `node tools/game-page/onbtest.js <출력폴더>`로 잘못된 줄, 재실행, 첫 후속 카드, 기존 세이브 및 플래그를 확인한다. 기존 `ftuetest.js`는 같은 시나리오를 실행한다. 360px의 한·영 버튼 검수 항목과 문구 변경은 [버튼 문구 §1~2](../button-copy-360.md)에 있다.
- 시즌 장면은 일반 전신 흐름으로 `f51`을 사용한다. 마지막 대사를 읽으면 **꾸미기 구경**이 열리고, 누르면 조각 교환소로 간다.
- Android의 기존 첫 터치 스모크 `scripts/android-fresh-touch.cjs`는 구 FT 단계와 코치 선택자를 사용한다. 다음 기기 검증에서 `__onb()`를 읽도록 교체하는 작업이 남아 있다.
