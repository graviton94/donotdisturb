# 알리 대사 v2

## 1. 페르소나와 넘겨받을 파일

알리는 폰에 사는 명랑한 알림 비서다. 알림이 쌓이면 먼저 놀라고, 연쇄가 터지면 같이 신난다. 플레이어가 막혔을 때는 짧은 힌트를 건넨다. 느낌은 구체적인 말과 소리로 낸다. “띵동, 알리 왔어요!”는 성격과 상황을 같이 전하고, “번개가 반짝거려요!”는 다음에 볼 곳을 가리킨다.

| 층 | 적용 |
|---|---|
| SD | 판이 움직일 때 흘려보는 반응과 가벼운 제안. 한 장을 표시한다. |
| 기본 비율 | 판을 멈추고 보는 소개·이정표·첫 경험. 페이지마다 추천 F 포즈를 붙였다. |
| UI와 팝핑 글자 | 수치, 잠금 조건, 결제 확인, 손실 범위, 버튼 이름과 연쇄 단계는 화면에서 전달한다. |

- 원본은 같은 폴더의 [lines-v2.json](lines-v2.json). `ko`와 `en`의 `|`는 **같은 페이지의 변형 선택자**다. 장면 안의 페이지 순서는 이 문서에 있다.
- `scene: "sd"`의 `art`는 A~E 스티커 ID, `scene: "full"`의 `art`는 F 스탠딩 ID다. 대화 장면에는 `<art>-calf.webp`를 쓰며 위치는 페르소나의 F 컷별 좌·중·우를 따른다. 첫 조작 안내에서 실제로 터치해야 할 때는 대화 페이지를 닫고 강조 표시를 띄운다.
- `alli_name`은 화자 이름으로 쓰는 라벨이다. 이름 하나를 그대로 가져가며, 따로 말풍선을 열지 않는다.
- 영어도 같은 시점의 감정이나 행동을 전한다. 감탄사 뒤는 쉼표로 이어서 한 페이지로 읽히게 했다. 버튼이 결제를 확정하거나 알림 판을 초기화한다는 설명은 UI 계약에 맡긴다.

## 2. 기존 키 전체 판정

판정은 키 단위다. `OK`는 기존 표현을 활용해도 되는 키, `고침`은 한 언어에서라도 말투·호흡·행동 맥락을 고쳐야 하는 키다. `삭제`는 호출 목록에서 제외하자는 뜻이다. 27개 기존 키 이름은 JSON에 모두 보존했다.

| 키 | 판정 | 한국어·영어 확인 및 변경 이유 |
|---|---|---|
| `alli_best` | 고침 | “최고 기록! 알리가 봤어요!”와 “New best! Alli saw it!”은 두 토막이다. “신기록이에요”의 기쁨을 살리고 지난 기록을 넘었다는 변형을 더했다. |
| `alli_buy` | 고침 | “새 앱이다!”의 반말 감탄을 해요체로 바꿨다. 영어는 새 앱 구매가 성공한 순간에만 맞는 환영 문구를 유지했다. |
| `alli_c4` | 고침 | “오! 연쇄다!”는 반말이고 “Ooh! A chain!”은 둘로 끊긴다. “바로 그거예요!”와 가벼운 연쇄 소리를 남겼다. |
| `alli_c6` | 고침 | “와르르! 완전 멋져요!”는 감탄과 반응이 갈라지며 “Crash!”는 앱 다운과 헷갈린다. 이어 터지는 연쇄에 반응하고, “손에서 불나요”는 손끝이 반짝이는 장난으로 바꿨다. |
| `alli_c9` | 고침 | “전설이다”는 반말이고 “기절할 뻔했어요”는 다운과 구분하기 어렵다. 한국어·영어 모두 놀람을 한 문장으로 압축했다. |
| `alli_crash` | 고침 | 기존 두 문장을 나누고 알림 판의 앱 중지로 대상을 밝혔다. 실제 서비스 장애나 폰 고장에 연결할 대사가 아니다. |
| `alli_cta` | 고침 | “우와! 이거 해 봐요!”는 감탄을 별도로 끊고, 영어 “Try this!”는 지시처럼 들린다. 알리와 같이 해 보자는 질문으로 바꿨다. |
| `alli_cta_buy` | 고침 | “사 봐요!”, “Get it!”은 급하게 구매를 유도하는 말로 읽힌다. 앱과 상점을 구경하는 제안으로 바꿨다. |
| `alli_cta_claim` | 고침 | “얼른 받아요!”와 “Take it quick!”에 있는 재촉을 뺐다. 받을 수 있는 선물을 발견한 기분을 남겼다. |
| `alli_cta_fever` | 고침 | “번개 꽉 찼어요! 피버 켜요!”와 영어도 두 부분으로 갈린다. 켜 볼지 묻거나 번개를 가리키는 짧은 변형으로 나눴다. |
| `alli_cta_reset` | 고침 | “엄청 남아요”, “you keep a ton”은 초기화의 효과를 뭉뚱그려 약속한다. 결과를 확인하는 시트로 안내한다. |
| `alli_cta_sheet` | 고침 | “우와! 이것도 봐요!”의 두 호흡을 줄이고, 이미 보는 대상을 다시 가리키는 대신 열어 볼지 묻는다. |
| `alli_cta_up` | 고침 | “우와! 이거 강화해 봐요!”는 둘로 끊긴다. 용어의 설명을 UI에 두고 아이 말투의 “키워 볼까요?”를 썼다. |
| `alli_energy` | 고침 | 기존 한국어 첫 줄과 영어 둘째 줄이 길다. 충전 뒤 즉시 행동하라는 느낌을 빼고 배터리와 함께 쉬는 소리를 넣었다. |
| `alli_fever` | 고침 | “막 밀어요!”, “Swipe like crazy!”는 몰아붙이는 지시다. 피버가 켜진 순간과 반짝이는 효과에 환호한다. |
| `alli_fever_end` | 고침 | “끝났다!”는 반말이다. “next fever soon”은 다음 시점을 약속한다. 끝난 순간과 번개 재충전 힌트를 각 변형에 나눴다. |
| `alli_hello` | 고침 | “띵동!”을 본문에 연결했다. “기다렸어요?”와 영어의 “did you wait for me?”를 다시 와야 한다는 압박 없이 인사하는 변형으로 바꿨다. |
| `alli_inbox_empty` | 고침 | “이따 또 와요!”와 “Come back later!”는 비어 있는 상태에서 재접속을 재촉한다. 지금 비어 있다는 사실만 다정하게 전달한다. |
| `alli_level` | 고침 | “레벨 업! 짜잔!”은 팝핑 글자 두 개를 이어 놓은 형태다. 감탄과 올라갔다는 반응을 한 문장으로 바꿨다. |
| `alli_name` | OK | “알리”와 “Alli”를 화자 라벨에 그대로 사용한다. |
| `alli_return` | 고침 | “왔다!”는 반말이고 “I waited so long!”은 기다린 시간을 부담으로 준다. 돌아온 것을 반기거나 모아 둔 보상을 가리킨다. |
| `alli_reward` | 고침 | “득템”과 “Loot time”은 장르 은어다. “선물이에요”를 살리고 감탄을 쉼표로 잇는다. |
| `alli_spam_call` | 고침 | “괜히 받았어요”와 “Shouldn't have picked up”은 오선택을 탓하는 말로 들린다. 전화를 받고 스팸임이 드러나는 순간에만 쓴다. |
| `pt_cta` | 삭제 | 두 i18n 파일에만 남은 미호출 키다. “바로 돼요”와 “it's done”은 현재 바로 실행 버튼이 시트를 여는 경우까지 성공을 약속한다. 구버전 참조에 대비해 안전한 폴백 원문을 보존했다. |
| `pt_deck` | 고침 | “새 카드!”는 제목처럼 끊기고 “새”는 포인터가 미장착 보유 카드를 모두 찾는 현재 조건과 맞지 않는다. 덱을 열거나 카드를 고르는 안내로 정리했다. |
| `pt_fever` | 고침 | “번개를 톡!”은 미완 문장이다. 게이지가 준비된 상태에서 번개를 눌러 켜는 동작 하나로 잇는다. |
| `pt_inbox` | OK | “선물은 여기 모여요”, “여기서 선물을 받아요”처럼 구어체 참여 동작이라 방향을 유지했다. “전부”와 영어의 “all”을 빼서 표시 범위를 단정하지 않는다. |

확인한 혼용은 반말 어미(“연쇄다”, “전설이다”, “끝났다”, “왔다”, “새 앱이다”), UI 제목처럼 끝나는 단편(“레벨 업”, “새 카드”, “번개를 톡”), 어른스러운 장르 은어·효율 보장(“득템”, “엄청 남아요”)이다. 기존 27개 알리 키 안에서 한국어 `-습니다` 종결은 발견되지 않았다. 화면의 시스템 문구는 그 층에 그대로 둔다.

## 3. 화면에 연결할 장면

### 플레이 중 SD

| 타이밍 | 키 |
|---|---|
| 연쇄가 확정됐을 때 해당하는 가장 높은 단계 | `alli_c4`, `alli_c6`, `alli_c9` |
| 최고 기록 확정 · 레벨업 | `alli_best`, `alli_level` |
| 피버 시작 · 종료 · 밀기 에너지 부족 | `alli_fever`, `alli_fever_end`, `alli_energy` |
| 인사 · 복귀 정산 · 보상 받기 · 앱 구매 성공 · 유료 상품 지급 카드 | `alli_hello`, `alli_return`, `alli_reward`, `alli_buy`, `alli_purchase_paid` |
| 전화 수신 · 차단 성공 · 받은 전화가 스팸으로 드러남 | `alli_spam_ring`, `alli_spam_block`, `alli_spam_call` |
| 반복 앱 다운 · 받을 보상이 없는 모음함 · 평온하게 대기 | `alli_crash`, `alli_inbox_empty`, `alli_idle` |
| 다음 행동 받기 · 강화 · 구매 · 피버 · 초기화 · 시트 열기 | `alli_cta_claim`, `alli_cta_up`, `alli_cta_buy`, `alli_cta_fever`, `alli_cta_reset`, `alli_cta_sheet` |
| 다음 행동 공통 폴백 | `alli_cta` |
| 첫 포인터 보상 · 피버 · 덱 | `pt_inbox`, `pt_fever`, `pt_deck` |

초기화 제안에는 결과를 미리 보는 기존 시트로 가는 버튼을 붙인다. 전화 반응 중에는 수락과 차단 결과를 섞지 않는다. 모음함의 도전 같은 실행 항목은 보상 수령과 별도로 표시할 수 있다. 빈 모음함 대사는 받을 보상이 없을 때 사용한다. 대기 혼잣말은 판이 쉬고 안내·팝업·행동 제안이 없을 때만 띄운다.

### 세계관 소개와 첫 안내

세계관 소개는 다음 네 장. 장면에 들어갈 때 변형 인덱스를 고르고 네 장에 공통으로 사용한다. 어떤 묶음을 골라도 인사, 폰 속의 집, 쌓인 알림 발견, 정리 제안 순서가 이어진다.

| 페이지 | 키 | 그림 |
|---|---|---|
| 인사 | `alli_world_greet` | f11 |
| 폰 속의 집 | `alli_world_home` | f12 |
| 쌓인 알림 | `alli_world_pile` | f31 |
| 함께 정리 | `alli_world_team` | f44 |

| 첫 안내 단계 | 키 | 그림 | 연결 조건 |
|---|---|---|---|
| 시작 | 세계관 소개 네 장 | 위 표 | 기존 첫 시작 소개와 같은 타이밍 |
| 밀기 | `alli_tutorial_swipe` | f15 | 특정 줄을 강조할 수 있게 준비되었을 때 |
| 합치기와 연쇄 | `alli_tutorial_chain` | f13 | 같은 앱이 닿는 동작을 안내할 때 |
| 다음 앱 찾기 | `alli_tutorial_goal` | f14 | 첫 구매 목표를 향해 진행할 때 |
| 첫 구매 | `alli_tutorial_buy` | f12 | 첫 구매 버튼이 실제로 열렸을 때 |
| 첫 강화 | `alli_tutorial_upgrade` | f24 | 첫 강화 버튼을 강조할 때 |
| 쉬는 동안의 수입 | `alli_tutorial_offline` | f45 | 오프라인 보상 도움말 단계 |
| 안내 마침 | `alli_tutorial_done` | f26 | 안내를 완료했을 때 |

밀기에서 합치기까지 한 번에 성공하면 합치기 힌트를 반복할 필요가 없다. 자동 정리 단계는 현재 안내에서 제거됐으므로 해당 대사도 없다. 앱·강화 소개가 첫 안내와 겹치면 첫 안내를 우선한다.

### 기능이 열릴 때

각 줄은 처음 접근할 수 있는 실제 타이밍에 한 번 표시하는 독립 세트다. 별도 해금이 없는 진입점은 첫 설명을 보여 줄 때만 쓴다. 해금 카드에 붙는 반응은 SD로 두고, 아래 F 대사는 카드를 닫은 뒤 독립 대화에서 쓴다. 다음 단계 레벨, 잠금 횟수, 보상값은 현재 UI 값을 그대로 보여 준다.

| 기능 | 키 | 그림 |
|---|---|---|
| 앱 상점 | `alli_unlock_shop` | f14 |
| 앱 강화 | `alli_unlock_upgrade` | f24 |
| 덱 | `alli_unlock_deck` | f12 |
| 시너지 | `alli_unlock_synergy` | f22 |
| 밀기 배터리 | `alli_unlock_battery` | f41 |
| 보조배터리 | `alli_unlock_power_bank` | f12 |
| 피버 | `alli_unlock_fever` | f21 |
| 이벤트 카드 | `alli_unlock_event_cards` | f12 |
| 알림창 강화 | `alli_unlock_assists` | f14 |
| 프로 앱 | `alli_unlock_pro` | f23 |
| 게임 카테고리 앱 | `alli_unlock_game_apps` | f25 |
| 받을 것 모음함 | `alli_unlock_inbox` | f14 |
| 앱 도감 | `alli_unlock_book` | f12 |
| 출석 | `alli_unlock_attendance` | f11 |
| 일일 미션 | `alli_unlock_missions` | f13 |
| 업적·칭호 | `alli_unlock_achievements` | f23 |
| 일일 도전 전용 판 | `alli_unlock_daily_challenge` | f16 |
| 순위표 | `alli_unlock_leaderboard` | f22 |
| 조각 교환소 | `alli_unlock_cosmetics` | f25 |
| 스팸 필터 | `alli_unlock_spam_filter` | f16 |
| 방해 차단 | `alli_unlock_interrupt_block` | f44 |
| 방해 금지 카드 | `alli_unlock_dnd` | f43 |
| 장기 성장 목표 | `alli_unlock_growth` | f24 |
| 공장 초기화 | `alli_unlock_reset` | f41 |
| 클라우드 동기화 | `alli_unlock_cloud` | f12 |
| 백업 상점 | `alli_unlock_backup_shop` | f14 |
| 클라우드 상점 | `alli_unlock_cloud_shop` | f14 |
| 프리미엄 별 | `alli_unlock_premium` | f22 |
| 보상형 광고 | `alli_unlock_ads` | f14 |
| 데이터 상점 | `alli_unlock_data_shop` | f12 |
| 패스 혜택 | `alli_unlock_pass` | f12 |

### 큰 장면

| 타이밍 | 키 | 그림 |
|---|---|---|
| Lv 25 · 50 · 75 최초 도달, 레벨업 카드 확인 뒤 | `alli_milestone_25`, `alli_milestone_50`, `alli_milestone_75` | f21, 가운데 |
| 첫 초기화가 성공해서 새 판을 열었을 때 | `alli_first_reset` | f44 |
| 첫 동기화 성공 | `alli_first_sync` | f22 |
| 새 꾸미기 시즌 · 한정 이벤트 시작을 처음 확인할 때 | `alli_season_start`, `alli_event_start` | f25 · f21 |
| 실제 유료 구매 지급 확인 및 완료 카드 닫은 뒤 | `alli_purchase_thanks` | f23 |
| 첫 앱 다운 이벤트에서 재시작 버튼이 보일 때 | `alli_first_down` | f36 |

첫 앱 다운의 대화를 띄울 때는 배경 이벤트의 자동 진행을 멈추고, 대화 확인 후 재시작 버튼에 돌아간다. 같은 다운에서 SD 반응을 겹쳐 띄우지 않는다. 평소 연쇄·레벨업 반응과 이정표가 겹치면 이정표가 우선한다. 유료 구매 완료 카드에 말풍선을 띄우면 SD를 쓴다. 감사 대화는 완료 카드를 확인한 뒤 별도 장면으로 연결하며, 한 거래에서 같은 메시지를 반복할 필요는 없다.

## 4. 해요체 적용과 검증

| 참고한 말의 형태 | 알리용으로 새로 쓴 예 | 적용 장면 |
|---|---|---|
| 발견하고 한마디 `~예요` | “우와, 선물이에요!” | 선물·기록·첫 발견 |
| 같이 해 보자는 `~볼까요?` | “덱을 열어 볼까요?” | 가리키기·선택 |
| 방금 본 일 `~했어요 / ~왔어요` | “앗, 스팸 전화였어요!” | 전화·구매 결과 |
| 소리와 행동 `쓱 / 톡` | “이 줄을 쓱 밀어 봐요!” | 짧은 조작 힌트 |
| 고마움을 가까운 말로 `~줘서 고마워요` | “골라 줘서 고마워요!” | 성공 지급 뒤 감사 |

원문은 공개 게임의 장면 구성과 한국어 어미의 차이를 참고했다. 대사집에 쓴 문장은 알리용으로 작성했으며 기존 프로젝트 대사 중 기준에 맞는 부분은 유지했다.

82개 키(SD 31개, 기본 비율 51개). 이름 라벨을 뺀 81개 키의 변형 수·한영 대응·종결 부호·숫자·길이·포즈 ID를 정적으로 검사했다. 언어별 168개 변형을 확인했다. 실제 최장 문장은 한국어 15자, 영어 32자이며 공백과 문장부호를 포함한다. 장면을 연결할 때도 `|`로 페이지를 나누지 않는다.

## 5. 참고 출처

### 프로젝트 원본

- `ccr-9efafd3c-bh5fdz`의 `d6b8812`, `docs/design/mascot/persona.md`의 「성격」, 「말투 규칙」, 「스탠딩 일러스트 F0~F4」, 「SD 알리 vs 기본 비율 알리」. [페르소나 원본](./persona.md)
- 같은 브랜치의 `5a2c52a`, `docs/design/copy-tone.md`의 첫 표와 「알리 말풍선 층」. [문구 원본](../copy-tone.md)
- 같은 브랜치의 `5a2c52a`, `tools/game-page/i18n/ko.json` 및 `tools/game-page/i18n/en.json`의 `alli_*`와 `pt_*` 키 전체. [한국어 원본](../../../tools/game-page/i18n/ko.json) · [영어 원본](../../../tools/game-page/i18n/en.json)
- 같은 브랜치의 `d6b8812` 트리, `tools/game-page/game.tpl.html`의 `ftue`, `alliLine`, `alliPages`, `alliOffer`, `firstPointers`, `crash`, `shadeTiles`. 단계와 호출 시점만 대조했다. [호출 원본](../../../tools/game-page/game.tpl.html)

### 외부

- **A Dark Room** 모바일판이 있는 증분 게임. `master`의 `script/room.js`에서 건축가의 `availableMsg`와 `updateBuilderState`를 읽었다. 건축가가 새 일이 열리는 때 짧게 반응하는 구조를 참고해 알리의 기능 소개를 첫 개방 시점에 배치했다. [공개 원문](https://github.com/doublespeakgames/adarkroom/blob/master/script/room.js)
- **Cookie Clicker** 방치형 캐릭터 대사. 공개 미러 `master`의 `loc/KO.js`에서 `Ticker (grandma)`와 `Cookie blab`을 대조했다. 평상시 혼잣말을 여러 줄로 돌리는 구조와 `-란다`, `-습니다`, `-어요`가 주는 거리 차이를 참고했다. “고마워요”처럼 짧은 해요체 어미만 참고하고 할머니의 반말, 윽박, 참여 재촉은 알리에게 쓰지 않았다. [한국어 원문](https://github.com/ozh/cookieclicker/blob/master/loc/KO.js)
- **Dungeon Janitor** PuzzleScript 퍼즐 예제. `master`의 `src/demo/dungeon janitor.txt` 중 `LEVELS`의 `MESSAGE`에서 조작과 조작 사이에 들어가는 주인공 혼잣말을 읽었다. 방의 변화에 반응하는 짧은 말과 발걸음 의성어를 참고해 알리는 막 들린 알림 소리와 방금 벌어진 연쇄에 반응하게 했다. [공개 원문](https://github.com/increpare/PuzzleScript/blob/master/src/demo/dungeon%20janitor.txt)
- **Ren’Py Tutorial** 비주얼노벨 안내 캐릭터 아일린. `master`의 `tutorial/game/script.rpy` 중 `start`·`tutorials`와 `tutorial/game/tl/korean/script.rpy`의 인사·마무리를 비교했다. 인사하고 함께 할 일을 제안하는 순서, 대화와 포즈를 같이 바꾸는 방식, 선택 전에 안내를 한 번 끝내는 흐름을 참고했다. 한국어판의 “~이야”, “~해 봐” 같은 친근한 반말 형태는 알리의 해요체 기준에 맞춰 “~예요”, “~해 봐요”로 적용했다. [영어 원문](https://github.com/renpy/renpy/blob/master/tutorial/game/script.rpy) · [한국어 원문](https://github.com/renpy/renpy/blob/master/tutorial/game/tl/korean/script.rpy)
