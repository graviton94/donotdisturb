# 미르 기본 비율 장면 신호

## 1. 화면 계약과 저장

첫 실행 v3는 세계관을 두 장으로 줄인다. 시작과 첫 후속 안내의 전신 페이지는 별도로 센다. [첫 사용자 흐름 v3](../design/mascot/onboarding-v3.md#2-기존-키와-첫-조작-계약) 기존 대사집의 `scene=full` 47개 키는 본문과 그림 원본을 유지한다. 발생 조건은 §2~3, 실제 표시 등급은 §4를 따른다. 코어는 판이 실제로 바뀐 API의 **응답 최상위**에 `alliScenes`를 추가한다. UTC 시즌·이벤트와 구매 감사는 다음 본편 `snapshot()`에서 확인한다. 기존 애니메이션 `beats`는 그대로 온다.

```json
{"alliScenes":[
  {"key":"alli_unlock_event_cards","id":"alli_unlock_event_cards","tier":"full"},
  {"key":"alli_unlock_synergy","id":"alli_unlock_synergy","tier":"sd","art":"b04"},
  {"key":"alli_unlock_assists","id":"alli_unlock_assists","tier":"merged","mergeInto":"level_up:unlocks"}
]}
```

`key`는 대사 키, `id`는 노출 중복 제거용 식별자다. 일반 장면은 둘이 같고, 시즌은 `season:<회차>`, 이벤트는 `event:<카탈로그 ID>:<UTC 시작 밀리초>`다. `detail`은 앱 다운의 앱 ID, 시즌 회차, 이벤트 ID, 구매 상품 ID가 있을 때만 추가한다.

- 요소는 조건이 확인된 순서다. `tier=full`만 기존 전신 대기열에 넣고 조작 가능 60초 간격을 쓴다. `tier=sd`는 `art`에 지정된 스티커와 같은 `key`의 한 줄을 쓴다. `tier=merged`는 `mergeInto`가 가리키는 기존 안내의 일부로 처리한다. 레벨업 카드에는 SD를 쓰고, 이정표 대화는 카드를 확인한 뒤 연다. 초반에는 현재 안내에 해당하는 것부터 보여 준다.
- 코어가 응답을 구성할 때 `Account.alliSceneHistory`에 수령 표시를 기록한다. 같은 세션·같은 저장에서 되풀이되지 않는다. `SaveCodec` 버전은 그대로이고, 예전 저장은 완료 레벨·누적 지표·구매 이력에서 확인할 수 있는 장면을 이미 지나간 것으로 처리한다. 확인할 수 없는 기록은 이후 첫 실제 성립 때만 기록한다.
- Android 호스트는 `GameBridge.callLocked`에서 `alliScenes`가 있는 응답을 넘기기 전에 저장한다. 달력과 구매 감사가 생기는 `snapshot`에도 같은 조건을 쓴다. 화면은 받은 대화 중 아직 띄우지 않은 장면을 기기에도 보관하고, 표시한 ID는 다시 쓰지 않는다. 코어 테스트는 `WebSession.save()` → 새 세션 복원 경계를 검증한다. [화면 브랜치 `7cf6de0` · docs/status/screen.md 「12/4 비공개 테스트 화면 연결」](../status/screen.md#124-비공개-테스트-화면-연결-lead-4fb5f1d5057d8c-인계분)
- 장면 큐는 같은 `id`를 다시 예약하지 않는다. 도전 판과 본편 지표를 섞지 않는다. 화면에서 결제 취소·복원 안내에는 구매 감사 대화를 예약하지 않는다. Play 지급 콜백 성공 후 뜬 완료 카드 곁에, 본편 스냅샷의 구매 ID가 방금 끝난 상품과 같을 때 SD 한 줄을 표시한다.
- 시즌 직전까지 미접속했다면 예전 시즌을 차례로 보여 줄 필요 없이 현재 회차 하나를 보낸다. 이벤트마다 마지막 시작 시각, 시즌은 마지막 회차만 저장한다. 평생 키 목록도 등록된 장면 수로 제한한다.

## 2. 첫 안내와 특수 장면

| 대사 키 | 신호를 보내는 조건 |
|---|---|
| `alli_tutorial_swipe` | 처음 성공한 본편 밀기. `Stat.Swipes == 1`. 안내는 실제 입력을 받기 전에 화면의 첫 조건으로 보여 줄 수 있고 코어 신호는 통과 확인에 쓴다. |
| `alli_tutorial_chain` | 처음 `Beat.Merged`와 양수 연쇄가 함께 나온 본편 밀기. |
| `alli_tutorial_goal` | 같은 첫 합치기 정산이 끝나 다음 앱 목표를 안내할 수 있을 때. |
| `alli_tutorial_buy` | 첫 성공 `buy(app)`. 앱 구매 전 가이드의 강조는 현재 화면의 목표 열림 표시를 사용한다. |
| `alli_tutorial_upgrade` | 첫 성공 `upgrade` 또는 `upgradeN`. 향후 같은 요청에 재전송하더라도 이 대사는 한 번이다. |
| `alli_tutorial_offline` | 처음 유료 P 강화의 성공으로 복귀 도움말을 설명할 수 있는 상태. |
| `alli_tutorial_done` | 위 도움말 조건을 거친 뒤 첫 성공 본편 밀기 또는 유효 오프라인 정산. |
| `alli_unlock_reset` | 성공 응답의 본편이 `level >= rules.resetLevel`에 처음 도달해 문을 열었을 때. 유효 지급을 동반한 과거 초기화도 이 조건을 충족한다. |
| `alli_first_reset` | `reset`이 실제로 파일을 주고 평생 유효 초기화가 0 → 1. |
| `alli_unlock_cloud` | `Engine.canSync(state, now)`가 처음 참일 때. 시간 조건만 풀리면 본편 스냅샷으로도 보낸다. |
| `alli_first_sync` | `sync`에서 실제로 GB를 주어 `cloud.syncs`가 0 → 1. |
| `alli_milestone_25`, `alli_milestone_50`, `alli_milestone_75` | 평생 본편 최고치 `max(level, backup.bestLevel)`가 각각 Lv25·50·75에 처음 닿음. 여러 이정표를 건너뛰면 낮은 것부터 모두 보낸다. |
| `alli_first_down` | 첫 실제 `Alert.Crash` 행이 본편에 있음. 한 밀기 안에서 이미 건드렸다면 `Beat.Swiped`의 충돌 행도 인정한다. `detail`은 앱 ID. |
| `alli_season_start` | 첫 본편 스냅샷의 `Cosmetics.rotation(now)`가 마지막 표시 회차보다 큼. |
| `alli_event_start` | 본편 스냅샷 때 `LiveTuning.eventAt(now)`의 유효 시작 시각이 해당 이벤트의 마지막 기록보다 새로움. |
| `alli_purchase_thanks` | 실제 지급에 성공한 코어 상품이 감사 대상을 저장하고, 이후 본편 스냅샷에서 한 번 꺼낸다. 결제 콜백과 연결할 때 복원·갱신·취소는 화면에서 걸러낸다. |

## 3. 기능별 첫 사용 또는 개방

항상 접근 가능한 메뉴는 초기화처럼 가상의 레벨 잠금을 두지 않는다. 첫 사용이나 먼저 알려 줄 이유가 생긴 때 신호를 낸다.

| 대사 키 | 코어 조건 |
|---|---|
| `alli_unlock_shop` | 본편 성공 밀기와 함께 살 수 있는 미보유 앱이 있거나 시작 덱 밖의 앱을 이미 구매함. |
| `alli_unlock_upgrade` | 본편 성공 밀기와 함께 장착 앱 강화를 살 수 있거나 실제로 강화함. |
| `alli_unlock_deck` | 본편 밀기 이후 시작 덱 밖의 앱을 수집함. |
| `alli_unlock_synergy` | 성공 밀기 후, 시작 덱 밖의 앱을 하나 이상 장착했고 `Engine.activeSets > 0`. 시작 덱의 시너지는 첫 덱 변경을 경험한 뒤 소개한다. |
| `alli_unlock_battery` | 첫 안내 이후 에너지가 최대치보다 낮아짐. 무료 밀기 동안에는 배터리를 쓰지 않음. |
| `alli_unlock_power_bank` | 보조배터리 사용 뒤 초과 보유량이 생기거나 보조배터리 교환권이 들어옴. |
| `alli_unlock_fever` | 게이지 10,000bp 도달 또는 피버 실제 발동. |
| `alli_unlock_event_cards` | `Engine.eventSlots > 0`. |
| `alli_unlock_assists` | 최고 레벨이 첫 알림창 강화인 `Assist.Overload.unlockLevel`에 도달함. |
| `alli_unlock_pro` | 그 회차의 보유 앱 중 하나에 `engine.proLevel`을 충족함. |
| `alli_unlock_game_apps` | 활성 카탈로그에서 `gameExpansion` 앱에 레벨·초기화 조건을 모두 충족함. |
| `alli_unlock_inbox` | 밀기 시작 후 출석 수령 자격 또는 오프닝 조각 수령 자격이 생김. |
| `alli_unlock_book` | 시작 덱 밖의 첫 앱이 수집 기록에 들어옴. |
| `alli_unlock_attendance` | 밀기 시작 후 이날 출석 수령 자격이 있음. |
| `alli_unlock_missions` | 성공 밀기 후, 오늘 미션 중 최소 한 항목의 실제 진행이 목표에 도달함. |
| `alli_unlock_achievements` | 계정에 첫 업적 칭호가 들어옴. |
| `alli_unlock_daily_challenge` | 첫 도전 열쇠를 실제로 사용한 뒤 본편에 복귀한 성공 응답. |
| `alli_unlock_leaderboard` | 첫 도전 결과를 당시 리그의 본편 기록에 저장함. |
| `alli_unlock_cosmetics` | 조각 잔고가 처음 양수가 됨. |
| `alli_unlock_spam_filter` | 백업 상점에서 스팸 필터가 규칙상 열림. |
| `alli_unlock_interrupt_block` | 클라우드 상점에서 `QuietHours`가 규칙상 열림. |
| `alli_unlock_dnd` | 방해 금지 이벤트 카드를 보유함. |
| `alli_unlock_growth` | `GrowthProgress.active`가 참. |
| `alli_unlock_backup_shop` | 주기의 유효 초기화 횟수가 양수. |
| `alli_unlock_cloud_shop` | 첫 유효 클라우드 동기화 이후. |
| `alli_unlock_premium` | 프리미엄 선택권 또는 앱 별이 계정에 있음. |
| `alli_unlock_ads` | 보상형 슬롯의 첫 성공 지급이 사용 횟수에 반영됨. |
| `alli_unlock_data_shop` | 본편 성공 밀기 이후 실제 데이터 잔고가 양수일 때. |
| `alli_unlock_pass` | 패스 혜택 종료 시각이 현재보다 미래. |

## 4. 표시 분류

| 등급 | 대사 키 | 그림 또는 연결 위치 |
|---|---|---|
| 전신 | `alli_unlock_event_cards` | 판 변주가 처음 열리는 장면 |
| 전신 | `alli_unlock_fever` | 게임의 주요 보상 순간인 첫 피버 소개 |
| 전신 | `alli_milestone_25`, `alli_milestone_50`, `alli_milestone_75` | 이정표, 레벨업 카드 확인 뒤 |
| 전신 | `alli_first_reset`, `alli_first_sync` | 큰 진행 단계가 실제로 끝난 뒤 |
| 전신 | `alli_season_start`, `alli_event_start` | 달력에 따라 바뀌는 새 콘텐츠 · 시즌에는 f51 제안 |
| 전신 | `alli_first_down` | 첫 다운의 반전과 재시작 |
| SD | `alli_unlock_deck` | g07 · 첫 덱 편집 힌트 |
| SD | `alli_unlock_synergy` | b04 · 새 장착 시너지 |
| SD | `alli_unlock_battery` | c03 · 첫 배터리 감소 |
| SD | `alli_unlock_power_bank` | c04 · 예비 충전 |
| SD | `alli_unlock_game_apps` | d11 · 새 앱 종류 소개 |
| SD | `alli_unlock_book` | g09 · 앱 수집 첫 안내 |
| SD | `alli_unlock_missions` | a08 · 첫 목표 달성 |
| SD | `alli_unlock_achievements` | b09 · 첫 칭호 |
| SD | `alli_unlock_daily_challenge` | b08 · 첫 도전 뒤 |
| SD | `alli_unlock_cosmetics` | d11 · 조각을 얻은 뒤 |
| SD | `alli_unlock_spam_filter` | c06 · 새 스팸 대응 |
| SD | `alli_unlock_interrupt_block` | c11 · 새 방해 차단 |
| SD | `alli_unlock_growth` | a07 · 장기 목표 |
| SD | `alli_unlock_reset` | g05 · 초기화가 처음 가능할 때 |
| SD | `alli_unlock_cloud` | g06 · 동기화가 처음 가능할 때 |
| SD | `alli_purchase_thanks` | d12 · 구매 완료 카드 곁 |
| 합침 | `alli_tutorial_swipe` | `ftue:swipe` |
| 합침 | `alli_tutorial_chain` | `ftue:chain` |
| 합침 | `alli_tutorial_goal` | `ftue:goal` |
| 합침 | `alli_tutorial_buy`, `alli_unlock_shop` | `ftue:buy` |
| 합침 | `alli_tutorial_upgrade`, `alli_unlock_upgrade` | `ftue:upgrade` |
| 합침 | `alli_tutorial_offline` | `ftue:offline` |
| 합침 | `alli_tutorial_done` | `ftue:handoff` |
| 합침 | `alli_unlock_assists`, `alli_unlock_pro` | `level_up:unlocks` |
| 합침 | `alli_unlock_inbox`, `alli_unlock_attendance`, `alli_unlock_ads` | `sheet:inbox` |
| 합침 | `alli_unlock_leaderboard` | `challenge:result` |
| 합침 | `alli_unlock_dnd` | `sheet:deck` |
| 합침 | `alli_unlock_backup_shop` | `alli_first_reset` |
| 합침 | `alli_unlock_cloud_shop` | `alli_first_sync` |
| 합침 | `alli_unlock_premium` | `sheet:premium` |
| 합침 | `alli_unlock_data_shop` | `sheet:data` |
| 합침 | `alli_unlock_pass` | `sheet:pass` |

전신 10개, SD 16개, 합침 21개다. 기존 대사를 재사용한다. 합침은 대상의 기존 문구나 해금 목록이 같은 정보를 전하면 수령 표시만 한다. 초기화·동기화 후에는 같은 응답의 상점 소개를 기존 결과에 붙이며 이미 끝난 대화를 다시 열지 않는다. SD는 같은 응답·조작 순간에 여러 개가 도착하면 가장 관련 있는 한 줄만 쓰고, 대화가 끝날 때까지 묵혀 두었다가 연속 출력하지 않는다.

**화면 전환.** 기기에 이미 보관된 `vnQ`에도 이 분류를 한 번 적용하고 전신 10개 키만 남긴다. 새 신호는 `tier`로 분기한다. `id`·세이브의 수령 목록을 계속 사용한다. 신규 분류가 적용된 코어 응답과 구버전 응답을 함께 받으면 `tier`가 빠진 건 기존 키 분류표를 사용하면 된다.

## 5. 첫 1시간 대기열 재검증

아래는 `c7cee08`의 1차 분류 결과다. 첫 사용자 흐름을 함께 적용한 최신 재생은 [온보딩 검증 §3](../design/mascot/onboarding-v3.md#3-코어-검증)에 있다.

화면 브랜치 `ccr-9efafd3c-bh5fdz`의 `c3071f9`, `docs/status/screen.md` 「12/4 lead 778fe0b·2ee3c63 인계 반영」과 `tools/game-page/game.tpl.html`의 `lvBig`·`vnTry`를 기준으로 재생했다. 운영 v3 WebSession의 5프로필 × 8시드에서 같은 행동 응답을 두 번 분류했다. 첫 안내는 조작 가능 60초에 끝나는 조건이며, 첫 시간은 연속 60분, 첫날은 4×15분이다. 대화 읽기 시간은 조작 가능 시계 밖이다. 접속 경계에서도 남은 60초 공유 간격을 이어 썼다.

| 프로필 | 이전 첫 시간 전신 중앙 | 변경 첫 10분 / 첫 시간 / 첫날 | 변경 10분 대기열 |
|---|---:|---:|---:|
| 무과금 | 17 | 3 / 3 / 3 | 0 |
| 광고 | 19 | 3 / 3 / 3 | 0 |
| 월간 | 19 | 3 / 3 / 3 | 0 |
| 터보 | 19 | 3 / 3 / 3 | 0 |
| 울트라 | 19 | 3 / 3 / 3 | 0 |

40/40판에서 첫 시간 전신 8장 이하 조건을 충족했다. 이전에는 10분에 13~16개가 기다렸고 변경 뒤에는 40/40판에서 이미 비어 있었다. Lv5·10·15 통과를 사용한 전용 레벨업과 30초 초과 대기의 선행 배너도 재생했다. 60분 모델에서 이 선행 배너는 15회였다. 이 판정은 화면이 §4의 `tier` 분기와 기존 기기 대기열 정리를 연결한 뒤의 결과다. 계절·한정 이벤트가 동시에 시작되는 출시일 기기 실측은 이 시드 표에 포함하지 않았다. [요약 CSV](closed-test-opening-data/triage-summary.csv) · [표시 순서 CSV](closed-test-opening-data/triage-display.csv.gz)

```bash
./gradlew -p tools/economy-sim installDist
SIM_LIVE_RULES=1 tools/economy-sim/build/install/economy-sim/bin/economy-sim opening-presentation /tmp/dnd-triage.csv 8
```

## 6. 원본과 테스트

- `ccr-balance-port`의 `180b6a5`, `docs/design/mascot/lines-v2.json`의 `scene: "full"` 51개와 `docs/design/mascot/lines-v2.md` §3 「화면에 연결할 장면」. [대사 키](../design/mascot/lines-v2.json) · [연결 순서](../design/mascot/lines-v2.md#3-화면에-연결할-장면)
- `ccr-9efafd3c-bh5fdz`의 `90b4ead`, `docs/design/mascot/persona.md` 「SD 미르 vs 기본 비율 미르」. [장면 구분](../design/mascot/persona.md#sd-미르-vs-기본-비율-미르-123-확정)
- `ccr-balance-port`, `core/src/test/kotlin/com/graviton94/notificationcleaner/core/ClosedTestContractTest.kt`. 한 번만 켜지는 신호, 옛 저장, 새 세션 복원, 다중 레벨업, 도전 분리, 달력과 구매 지급을 검사한다. [코어 테스트](../../core/src/test/kotlin/com/graviton94/notificationcleaner/core/ClosedTestContractTest.kt)
