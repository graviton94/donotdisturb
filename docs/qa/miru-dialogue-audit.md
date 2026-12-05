# 미르 명찰·대화 정렬·온보딩 감사

## 1. 전신 장면의 이름표

화면 브랜치 `ccr-9efafd3c-bh5fdz` `e5d8df3`의 `tools/game-page/game.tpl.html` 「`vnShow`」에서 전신과 온보딩은 모두 `#vn .vn-nm`에 `$t('alli_logo_name')`을 쓴다. 같은 커밋의 `tools/game-page/i18n/ko.json`과 `en.json`에서 이 키는 각각 **미르**, **MIRU**다. 브라우저의 접근성 이름 `alli_name`은 **미르**, **Miru**다. `app/src/main/assets/game/index.html`에 들어간 사전도 네 값이 일치한다. 명찰은 대화가 열릴 때마다 다시 읽는다.

앱은 `app/src/main/java/com/graviton94/notificationcleaner/MainActivity.kt`의 `web.loadUrl`에서 APK의 게임 페이지를 연다. Git 이력상 `21d3373` 계열에 표시값 **알리**가 있었고 `50801fa`에서 이름을 바꿨다. 지금 저장소의 번들로는 제보와 같은 문구가 나오는 경로를 찾지 못했다. 제보에 사용한 APK에 어떤 사전이 들어 있었는지는 확인하지 않았다. 우선 해당 APK의 `assets/game/index.html`에서 같은 키를 비교한다. 거기에도 미르가 있으면 실제 화면의 이름표가 `#vn .vn-nm`인지 확인해 다른 화면 경로를 구분한다.

## 2. 세로 중앙 정렬 인계

같은 원본 파일에서 `onbRender`가 `board`와 `praise`에 `onb-high`를 준다. CSS의 `#vn.onb-high .vn-box`는 이 둘을 위에 올린다. 도크 안내는 `onb-dock`으로 별도 하단 높이를 쓰고, 나머지는 `#vn .vn-box`의 기본 하단 배치를 쓴다. 본문도 전신에는 `min-height:54px`, 온보딩 SD에는 `min-height:0`으로 달라 한 줄의 높이가 다르게 보인다.

| 항목 | 화면 세션 요청 |
|---|---|
| 대화 상자 | 전신과 온보딩 안내를 안전 영역 기준 공통 중앙 배치로 통일한다. 단계별 `onb-high`·`onb-dock`이 대화창의 세로 위치를 바꾸는 경로를 정리한다. |
| 본문 | 명찰과 다음 표시를 제외한 본문 영역 안에서 한 줄·두 줄 모두 세로 가운데로 맞춘다. 한국어와 영어의 줄 수가 바뀌어도 상자 중심이 그대로 있어야 한다. |
| 조작 행과 강조 | 중앙 배치 안에서 강조 영역과 상자가 겹치지 않게 공간을 나눈다. 직접 밀기에서는 반짝이는 행 전체가 보이고 기존처럼 해당 행을 밀 수 있어야 한다. |
| 확인할 장면 | 전신 인사, `hud_points`, `board`, 도크 단계, `swipe`, `praise`, 첫 해금, 일반 전신 장면을 차례로 확인한다. 이름표·스킵·시즌 행동 버튼도 본문과 겹치지 않아야 한다. |

## 3. 온보딩 대사 감사

첫 밀기 전까지 읽고 넘기는 장면이 **12장**이다. 인사 뒤에 기능 위치를 설명하는 말이 여럿 이어져 미르가 알림 때문에 당황했다가 플레이어의 첫 성공에 놀라는 흐름이 묻힌다. 우선 인사 → 알림이 밀려옴 → 같이 민다 → 미르가 더 놀란다의 흐름을 한 줄씩 살린다. 첫 조작과 덱처럼 정확한 설명이 중요한 줄은 짧게 둔다. 첫 밀기 전 장수 변경은 별도 흐름 제안이다. 아래 초안은 현재 단계 순서에서 읽을 수 있다.

| 키 | 판정·이유 | 한국어 검토안 | 영어 검토안 |
|---|---|---|---|
| `onb_greet` | 유지. 자기 이름을 1인칭으로 또렷하게 알려 준다. | 안녕, 저는 미르예요! | Hi, I'm Miru! |
| `onb_world` | 수정. 폰에서 벌어지는 일에 미르가 반응한다. | 앗, 알림이 줄을 섰어요! | Oops, the alerts lined up! |
| `onb_hud_points` | 수정. 강조 중인 숫자를 짧게 설명한다. | 알림을 치우면 P를 받아요. | Clearing alerts earns P. |
| `onb_hud_level` | 수정. 성장에 움직임을 주고 조건은 유지한다. | P가 쌓이면 레벨이 올라요! | Stack P and level up! |
| `onb_hud_battery` | 수정. 조작과 소모를 연결한다. | 슥 밀면 배터리를 써요. | A swipe uses battery. |
| `onb_board` | 수정. 그냥 같은 앱이 있다는 것보다 서로 닿는 조건을 분명히 한다. | 같은 알림이 닿으면 터져요! | Matching alerts touch and pop! |
| `onb_next` | 수정. 이 표시가 필요한 순간을 말한다. | 막히면 여기 봐요! | When you're stuck, look here! |
| `onb_dock_menu` | 수정. 설명이 이어지는 곳에서 짧게 허당기를 준다. | 메뉴가 여기 있었네요! | So that's where the menu is! |
| `onb_dock_shop` | 유지. 아직 잠긴 버튼을 누르라고 재촉하지 않는다. | 새 앱은 상점에서 만나요. | Find new apps in the shop. |
| `onb_dock_upgrade` | 수정. 자리보다 강화 결과를 말한다. | 강화하면 앱이 더 세져요! | Upgrades make apps stronger! |
| `onb_dock_deck` | 유지. 어떤 앱이 등장하는지 고르는 핵심이 잘 읽힌다. | 덱에서 나올 앱을 골라요. | Pick which apps show up. |
| `onb_dock_reward` | 수정. 보상의 위치를 미르가 맡는 일로 말한다. | 보상은 제가 모아 둘게요! | I'll keep your rewards here! |
| `onb_swipe` | 유지. 유일하게 밀 수 있는 줄을 곧바로 짚는다. | 반짝이는 줄을 밀어 봐요! | Swipe the glowing row! |
| `onb_praise` | 수정. 방금 본 폭발에 미르가 오히려 놀라는 장면이 된다. | 히익, 제가 더 놀랐어요! | Eep, that startled me too! |
| `onb_handoff` | 수정. 반복 칭찬을 한 번 덜고 조작권을 자연스럽게 넘긴다. | 이번엔 제가 구경할게요! | I'll watch you take over! |
| `onb_first_level` | 수정. 실제 레벨 카드에 즉시 반응한다. | 벌써 레벨이 올랐어요? | You leveled up already? |
| `onb_first_unlock` | 수정. 카드가 해금 이름을 보여 주고 미르는 궁금해한다. | 이건 저도 궁금해요! | Ooh, I'm curious too! |
| `onb_return` | 수정. 뒤에 돌아올 약속을 미르 자신의 말로 닫는다. | 또 열리면 제가 알려 줄게요! | I'll tell you what opens next! |

대사 후보는 한국어 17자, 영어 32자 안에서 한 장에 한 문장으로 검토한다. 구매를 압박하거나 겁주는 표현은 사용하지 않는다. 직접 밀기 전에 이탈이 계속되면 화면 세션과 첫 3~4장 안에 직접 밀기를 두고, 레벨·도크 설명은 해당 표시를 처음 실제로 쓸 때 한 줄씩 받는 대조안을 검토한다.

원본은 `ccr-9efafd3c-bh5fdz` `e5d8df3`의 `tools/game-page/game.tpl.html` 「`ONB_PAGES`·`onbRender`·`vnShow`」, `tools/game-page/i18n/ko.json` 및 `en.json`의 `onb_*` 키, `docs/design/mascot/onboarding-v3.md` §1–2와 `docs/design/mascot/persona.md` 「성격·말투 규칙」이다.
