# 첫 배터리 소진과 완충 알림

## 1. 플레이 흐름

배터리 소진은 한 판을 끝내고 다음 접속을 기다리는 자연스러운 구간이다. 첫 소진을 알려 주고 다음에 다시 밀 수 있는 시각을 설명한다. 기존 30칸·기본 1분당 1칸과 강화 효과를 유지한다.

1. 본편에서 첫 소진을 일으킨 밀기 연출이 끝나면 배터리를 밝히고 새 안내를 한 번 보여 준다. 피버 등으로 지금 계속 밀 수 있으면 실제로 쉬는 순간까지 기다린다. 재실행 시는 배터리가 이미 차 있다면 옛 안내를 끼워 넣지 않는다.
2. 미르가 소진에 반응하고 충전으로 대화를 잇는다. 카드에 현재 실제 충전 간격과 다음 한 칸·완충까지 남은 시간을 표시한다. 충전 강화로 53초라면 그대로 53초를 쓴다. 숫자는 카드가 담당한다.
3. 마지막 장에서 **완충 알림 받기**와 **괜찮아요**를 같은 단계에 놓는다. 이번 완충 알림 한 번을 보내는 선택이다. 알림을 받겠다고 고르면 지원하는 OS의 알림 권한을 요청한다. 이미 허용됐으면 예약으로 이어 간다. 거절이나 건너뛰기는 안내를 닫고 게임으로 돌아간다. 다음 소진 때 다시 권한을 물어보지 않는다.
4. 알림 허용 뒤에만 기기에 예약한다. 권한 창을 닫을 때 이미 다 찼으면 새 알림 없이 현재 완충 상태를 알려 준다. 앱 백그라운드에서 예상 시각이 되면 저장 상태를 다시 확인하고 실제 완충일 때 한 번만 표시한다. 화면에서 이미 완충을 확인했거나 계정·세이브를 바꿨으면 예약을 정리한다. 알림을 눌렀을 때 본편으로 돌아온다.

| 장 | 새 키 제안 | 한국어 | 영어 |
|---|---|---|---|
| 소진 반응 | `onb_battery_empty` | 앗, 배터리를 다 썼어요! | Oops, the battery ran out! |
| 충전 설명 | `onb_battery_recharge` | 그래도 한 칸씩 돌아와요. | But it fills one cell at a time. |
| 알림 선택 | `onb_battery_reminder` | 가득 차면 제가 알려 줄까요? | Want a nudge when it's full? |

## 2. 기존 온보딩 대사 연결안

현재 화면의 단계·스포트라이트 순서를 사용한다. 미르의 감정이 바뀌는 지점과 설명의 앞뒤를 연결한다. 같은 접속사를 모든 줄에 반복하지 않는다. 첫 해금과 첫 레벨업은 둘 중 한 장만 재생되므로 두 문장 모두 앞서 표시한 카드에서 이어져야 한다.

| 흐름 | 기존 키 | 한국어 제안 | 영어 제안 |
|---|---|---|---|
| 인사 | `onb_greet` | 안녕, 저는 미르예요! | Hi, I'm Miru! |
| 폰 속 상황 | `onb_world` | 근데 알림이 줄을 섰어요! | But look, the alerts lined up! |
| 치우는 이유 | `onb_hud_points` | 그래도 치우면 P를 받아요. | But clearing them earns P. |
| P에 이어 레벨 | `onb_hud_level` | 그 P가 모이면 레벨도 올라요. | That P levels you up, too. |
| 밀기 준비 | `onb_hud_battery` | 밀 때 쓸 배터리는 여기예요. | Here's the battery for swipes. |
| 판의 규칙 | `onb_board` | 자, 같은 알림이 닿으면 팡! | Now, matching alerts pop! |
| 헤맬 때 | `onb_next` | 막히면 여길 보면 돼요. | If you get stuck, look here. |
| 아래쪽으로 | `onb_dock_menu` | 그 아래엔 메뉴가 있어요. | That menu is just below. |
| 바로 옆 상점 | `onb_dock_shop` | 옆 칸은 새 앱 상점이에요. | Next is the shop for new apps. |
| 산 다음에 강화 | `onb_dock_upgrade` | 사 온 앱은 여기서 키워요. | Then make those apps stronger. |
| 키운 앱 중 선택 | `onb_dock_deck` | 그중 나올 앱을 골라요. | Then pick which apps show up. |
| 보상으로 마무리 | `onb_dock_reward` | 그리고 선물은 제가 모아요! | And I'll keep the goodies here! |
| 직접 해 볼 차례 | `onb_swipe` | 자, 반짝이는 줄을 밀어요! | Now swipe the glowing row! |
| 바로 반응 | `onb_praise` | 히익, 제가 더 놀랐어요! | Eep, that startled me too! |
| 넘겨주기 | `onb_handoff` | 이제는 제가 구경할게요! | I'll watch you take over now! |
| 첫 레벨 카드 | `onb_first_level` | 어라, 벌써 레벨업이에요! | Oh, you leveled up already! |
| 첫 해금 카드 | `onb_first_unlock` | 그 덕에 새 기능도 열렸어요! | That opened something new, too! |
| 일상 플레이 | `onb_return` | 그럼 또 열리면 알려 줄게요! | I'll tell you what opens next! |

## 3. 화면·호스트 인계와 검수

- 기존 실패 시 안내 `showBatteryEmpty`는 일반 소진 도움말에 쓴다. 첫 안내는 **성공한 마지막 밀기**에서 도착하는 코어 사실을 받아 연출 후 보여 준다. 이전 온보딩·대화·카드가 떠 있으면 사이에 끼워 넣지 않는다. 장면 표시는 기기에 1회로 기록한다. 현재 호스트는 일반 밀기를 비동기 저장하므로, 이 첫 신호가 포함된 밀기만 화면에 응답하기 전에 저장을 확정한다. 이후에는 기존 저장 흐름을 사용한다.
- 알림 권한과 예약은 화면 세션의 호스트에서 연결한다. 브리지 이름 제안은 `requestBatteryFullReminder()`다. 버튼을 누른 직후에만 호출하고, 시간은 화면이 보내 온 숫자 대신 현재 본편 코어 상태에서 읽는다.
- Android 13 이상은 **알림 권한**을 사용한다. 예약은 여유를 허용하는 로컬 작업으로 둔다. 작업이 실행될 때 재충전·보조배터리·강화로 시각이 바뀌었으면 실제 저장 상태에 맞춰 판정한다. 운영체제 상태에 따라 알림은 예상 시각보다 늦을 수 있다. 알림을 누르기 전 보상을 지급하거나 배터리를 채울 이유는 없다.
- 검수는 신규 첫 소진, 피버로 즉시 플레이 가능, 건너뛰기, 권한 거절·허용, 재실행, 완충 전 보조배터리, 백그라운드 완충, 알림 중복 여부다. 첫날 성과는 소진 후 도움말을 이해하는지와 다음 정상 플레이로 돌아오는지를 본다. 대기 시간을 없애는 것을 목표로 삼지 않는다.

현재 원본은 `ccr-9efafd3c-bh5fdz` `31e528c`의 `tools/game-page/game.tpl.html` 「`ONB_PAGES`·`showBatteryEmpty`」, `tools/game-page/i18n/ko.json`·`en.json`의 `onb_*` 키다. 말투 기준은 `docs/design/mascot/persona.md` 「성격·말투 규칙」이다.
