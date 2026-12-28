# Codex 인수인계 · 2026-12-28 저녁

Codex가 이 문서 하나로 이어서 일할 수 있게 적었다. **무엇을 읽고, 어디를 고치고, 무엇을 시험하고, 언제 끝난 것으로 보는지**만 있다. 배경과 옛 기록은 링크로 둔다. 다른 문서와 다르면 이 문서가 맞다(그다음이 [codex-tasks.md](codex-tasks.md)).

## 1. 지금 위치

| 항목 | 값 |
|---|---|
| 저장소 | `graviton94/donotdisturb` (공개) |
| 기준 브랜치 | `ccr-9efafd3c-bh5fdz`. Codex의 `90cca3a8`까지 합쳐져 있다 |
| Codex 브랜치 | `ccr-balance-port`. 시작할 때 기준 브랜치의 최신을 합친다. 끝나면 커밋을 알리고, Claude가 검토한 뒤 합친다 |
| Codex가 고치는 곳 | `core/`, `tools/economy-sim`, `docs/balance`, `.github/workflows`, `scripts/` |
| Codex가 고치지 않는 곳 | `tools/game-page`(화면), `app/`(X1의 `build.gradle.kts` 제외), `functions/`(서버). 문제가 보이면 적어서 넘긴다 |
| 규칙 정본 | `RuleSet.growthV1()` 하나 |

**하지 않는 것:** `main` 병합, Play 업로드, 서버 배포, 결제·App Check 설정 변경, 상품 ID·가격·패스 구성 변경. CI와 APK 빌드는 JY가 그때그때 허락한 때만. 커밋 제목에는 `[skip ci]`. 하지 않은 시험을 통과로 적지 않는다.

## 2. 읽는 순서 (문서와 볼 곳)

| 순서 | 문서 | 볼 곳 | 왜 |
|---|---|---|---|
| 1 | 이 문서 | 전부 | 할 일과 시험 |
| 2 | [codex-tasks.md](codex-tasks.md) | X7, X11, X12, "모든 작업에 똑같이" | JY 결정의 원문과 이유 |
| 3 | [jy-core-decisions.md](../balance/jy-core-decisions.md) | 전부 (한 쪽) | 정해진 것과 후보의 구분 |
| 4 | [day-pacing.md](../balance/day-pacing.md) | 맨 위 절 "첫 초기화 레벨 비교" | X11 수치 |
| 5 | [weekly-dungeon.md](../balance/weekly-dungeon.md) | "기록과 이전 저장", "레벨로 개방", "판과 보상 처리 제안" | X7 규칙. 그 아래 옛 표는 참고만 |
| 6 | [api-changes.md](../balance/api-changes.md) | 맨 위 두 절(X12 세트, X7 던전)과 "X9 사전 검토" | 화면이 읽는 필드 |
| 7 | [던전 화면 설명](../design/mockups/dungeon/README.md) | 그림 2장과 요청 목록 | 플레이어가 보는 모습 |
| 8 | [set-redesign.md](../balance/set-redesign.md) | "수다를 넣은 84일", 맨 아래 세부 5개 | X12 |
| 9 | [23장 완성 기준](../bible/23-done-criteria.md) | 1장(C1~C15), 2장(T1~T13), 3장 Codex 표 | 출시 기준과 날짜 |

## 3. 정해진 것과 아직인 것

**정해짐 (JY).** 다시 묻거나 다시 계산하지 않는다.

- C4 후반 속도는 현행 유지.
- 첫 공장 초기화는 밀기 수가 아니라 레벨로 늦춘다. 400번 안은 없앴다.
- 주간 던전은 재화별(P·백업파일·데이터·조각). 레벨로 연다. 최고 레벨 기준이라 다시 잠기지 않는다.
- 던전에서 못 깨거나 그만둬도 입장 1번을 쓴다. 보상은 일부만 준다.
- 던전 덱: 앱 레벨은 역대 최고, ★과 변이는 지금 붙어 있는 것.
- 기초 세트 4개: 방어 4/3번 막으면 배터리 +1, 점화 피버 중 +100/300%, 연쇄 3연쇄부터 번마다 +25/75%, 수다 남은 알림 +1/2.
- 후반 덱(인플루언서·코딩)은 나중에.
- **첫 공장 초기화는 Lv 22에 연다(12/28 밤 확정).** 첫 번째에만. 백업파일 식의 기준은 Lv 19 그대로.
- **던전은 값지고 오래 남는 재화일수록 뒤에 연다(12/28 밤 확정).** 그래서 순서는 **P → 백업파일 → 조각 → 데이터**. 앞의 데이터·조각·파일·P 순서는 버린다.

**계산으로 확인할 숫자(던전).** 값을 한곳에서 바꿀 수 있게 짜고, 계산 결과를 JY가 보기 전에는 던전을 게임에 켜지 않는다.

| 무엇 | 추천값 | 근거 |
|---|---|---|
| 던전이 열리는 레벨 | P **25** · 백업파일 **40** · 조각 **60** · 데이터 **80** | 순서는 JY 확정. P는 공장 초기화마다, 백업파일은 동기화마다 사라진다. 조각과 데이터는 계속 남고, 조각은 꾸미기에만, 데이터는 성장에도 쓴다 |
| 못 깼을 때 보상 | 그 층 보상 × 채운 비율 ÷ 2, 내림 | [weekly-dungeon.md](../balance/weekly-dungeon.md) |
| 한 종류만 나오는 주 | Lv 80부터. 그 전 사람에게는 보조 종류를 더해 두 종류 | [weekly-dungeon.md](../balance/weekly-dungeon.md) |
| 앱이 5개가 안 될 때 | 빈칸으로도 입장. 0개면 시작만 막음 | [weekly-dungeon.md](../balance/weekly-dungeon.md) |

## 4. 할 일 (위에서부터)

### 4-1. X11 첫 초기화 레벨 · 지금 시작

- **켜는 때:** JY가 확정했다. 아래 시험이 통과하면 `growthV1()`에 첫 번째 여는 레벨 **22**를 넣는다. 계산이 끝날 때까지 기다리지 않는다. 계산에서 문제가 보이면 숫자와 함께 알린다.

- **읽을 곳:** day-pacing.md 맨 위 절, [x11-method.md](../balance/x11-method.md).
- **고칠 곳:** `Rules.kt`의 `resetLevel`은 지금 두 가지 일을 한다. **여는 레벨**과 **백업파일 식의 기준**. 이것을 나눈다.
  - 여는 레벨로 쓰는 곳: `Engine.kt`의 `factoryReset`·`resetWall`·`resetTimeRatio`, `GrowthHelp.kt`의 `resetFirst`, `MiruScenes.kt`의 `reset`, `ProgressPresentation.kt`와 `WebSession.kt`의 새로 열림·`canReset`·`resetProgress`·초기화 권유.
  - 기준(19 그대로)으로 쓰는 곳: `Rules.kt`의 `backupLog`·`backupFiles`·`backupFilesExact`, `ContentDoc.kt`.
  - **하나씩 판단할 곳:** `Engine.kt`의 `firstRun`·`openingPermille`·첫 회차 도우미 두 곳, `syncEntryLevel`. 첫 회차 도우미가 Lv 19에서 끝나면 Lv 19~21이 비어 보일 수 있다. 어느 쪽으로 했는지와 이유를 적는다.
- **주의:** `RuleSet` 생성자는 JVM 한도 255칸에 닿아 있다. 새 항목을 바로 더하면 컴파일이 깨진다. `SetBook`처럼 묶은 자료형 안에 넣는다.
- **"첫 번째에만"의 뜻:** 초기화한 적이 한 번도 없는 계정(`everResets == 0`이고 동기화 0번)에만 22, 그 뒤로는 19.
- **새 시험**
  1. 새 계정 Lv 21: `canReset` 거짓, `factoryReset`이 `null`. Lv 22: 참.
  2. 한 번 초기화한 계정 Lv 19: 참. 동기화한 계정 Lv 19: 참.
  3. 같은 회차 P에서 받는 백업파일이 바꾸기 전과 같다.
  4. 새로 열림 안내가 Lv 22에서 한 번만 나온다. Lv 19에서는 나오지 않는다.
  5. 저장 → 불러오기 뒤에도 같다. 이미 초기화한 옛 저장이 다시 잠기지 않는다.
  6. 첫 번째 여는 레벨에 19를 넣으면 모든 결과가 바꾸기 전과 같다.
- **계산:** 지금은 시드 1개다. Free·Pass·Spend100 × 하루 12분·60분·첫날 3시간 × **시드 8개** × 84일을 추천값으로 돌린다. 첫날 3시간 월 10만에서 나온 30.8일 정체가 다른 시드에도 나오는지 본다.
- **통과:** 코어 시험 전부 통과. 첫 초기화 중앙값이 day-pacing.md의 Lv 22 줄(무과금 12분 5일째, 60분 2일째, 첫날 3시간 2일째)과 ±1일, 84일 초기화 39~40번·동기화 9~11번 범위(60분), 한 회차 5자리 이하. 정체가 14일을 넘는 시드가 있으면 숨기지 말고 수와 이유를 적는다.
- **넘길 것:** 응답의 `resetLevel`에 **그 계정에 지금 적용되는 여는 레벨**을 넣는다. 화면은 이 값을 그대로 "Lv N부터"로 쓴다. 화면은 고칠 것이 없다.

### 4-2. X7 주간 던전 코어 · 4-1 다음

> **12/29 연결 끝(Claude).** `662aa773`을 합치고 `GameBridge.kt`에 `dungeon(op, args)`를 이었다. 진짜 코어로 시작·밀기·나갔다 오기·실패·성공·포기를 확인했다(`tools/game-page/dungeonrealtest.js`). 던전은 계속 꺼져 있다.
> **Codex에 남은 것(새 발주를 받은 뒤):** ① 수입이 0일 때 P·파일 보상이 0이 된다(78/559, 100/361판). 최저 보상이나 다른 기준이 필요하다. 화면은 "지금은 받을 게 없어요"로 알린다. ② 덱에 앱이 하나면 알림이 모두 합쳐져 한 줄만 남는다. 최소 앱 수나 채움 알림을 정한다.

화면은 이미 게임에 들어 있다. `/api/meta`에 `dungeon`이 오면 도전 시트에 세 번째 탭이 생긴다. 지금은 오지 않아 숨어 있다. **아래 계산을 JY가 볼 때까지 규칙의 던전 스위치를 꺼 두고**(`dungeon`을 내려 주지 않음), 시험과 개발 서버의 시험용 저장에서만 켠다.

- **읽을 곳:** weekly-dungeon.md의 세 절, api-changes.md의 X7 절, [x7-screen-example.json](../balance/x7-screen-example.json), [x7-results.json](../balance/x7-results.json), [층별 표](../balance/late-growth-data/dungeon-floors.csv).
- **고칠 곳**

| 파일 | 할 일 |
|---|---|
| 새 파일 `Dungeon.kt` | 이번 주 종류 뽑기, 열림, 층 목표·보상, 덱 파워, 자동 편성, 판의 시작·밀기·끝 |
| `Monetization.kt`의 `Account`, `Save.kt` | 던전 최고 레벨(`dungeonPeaks`), 이번 주 기록, 진행 중인 판, 받은 표시 |
| `GrowthPath.kt`의 `seal` | 건드리지 않는다. Lv 10 미만이 빠지는 문제는 `dungeonPeaks`에서 푼다(`rankRecords`를 바꾸면 순위 입력이 바뀐다) |
| `WebSession.kt`의 `meta` | `dungeon` 덩어리. 하나도 안 열렸으면 아예 넣지 않는다 |
| `WebSession.kt`, `DevServer.kt` | 아래 요청 8개 |
| `GameBridge.kt` | **Claude가 한다.** 이름과 인자를 알려 주면 잇는다 |

- **화면이 보내는 요청.** 모두 `dungeonId`와 `revision`이 함께 간다. 응답의 `dungeon`은 새 목록 전체다.

| 하는 일 | 더 보내는 것 | 응답에 있어야 하는 것 |
|---|---|---|
| `saveDeck` | `ids`(쉼표로 이은 앱 id) | `ok`, `dungeon` |
| `autoDeck` | - | `ok`, `dungeon` |
| `start` | `floor` | `ok`, `dungeon`, 알림창 상태 |
| `move` | 일일 도전의 밀기와 같은 인자 | 일일 도전의 밀기와 같은 모양, 끝나면 `result` |
| `pause` / `resume` | `sessionId` | `ok`, `dungeon`, 이어하기는 알림창 상태 |
| `finish`(그만하기) | `sessionId` | `ok`, `dungeon`, `result` |
| `sweep`(바로 받기) | `floor` | `ok`, `dungeon`, `result` |

  실패는 `{"ok":false,"reason":"…"}`. 주가 바뀌었거나 `revision`이 옛것이면 이유와 함께 새 `dungeon`을 준다. 중복을 막는 `requestId`를 화면이 만들어야 하면 이름을 적어 준다.
- **판이 떠 있는 동안 `state.dungeonRun`(12/28 밤, 화면이 이 이름으로 읽는다).** `start`·`resume`·`move`의 `state`에 넣는다. `{"sessionId","dungeonId","floor","movesTotal","movesLeft","earnedP","goalP"}`. P는 문자열, 짧은 표기가 있으면 `earnedPShort`·`goalPShort`도.
  - `move`가 보내는 것은 `dungeonId`, `revision`, `sessionId`, `id`(민 줄). 응답은 본편 `swipe`와 같은 모양에 `dungeon`을 더한다. 목표를 채우거나 밀기를 다 쓰면 **그 응답에** `result`를 함께 준다. 마지막 밀기의 `state.dungeonRun`에도 끝난 값이 들어 있어야 한다.
  - 화면은 판이 떠 있는 동안 `dungeonRun`이 없는 `state`를 **버린다**(주간전은 `contest`, 일일 도전은 `challengeV2`가 없으면 버림). 못 밀었을 때와 `snapshot`의 `state`에도 넣는다.
  - 참고: 주간전 중에 부른 `panel`·`bm`의 `state`는 회차 시계가 아니라 본 게임 시계로 계산된다(`WebSession.snap(state, now)`). 그래서 `fever.ready`가 꺼지고 `nextRefill`이 빠진 채 온다. 화면에서 막았으니 급하지 않다. 던전 판도 같은 식이 되지 않게만 본다.
  - 판이 끝나거나 `pause` 하면 `/api/snapshot`은 본편 알림창을 그대로 준다. 앱이 죽었다 켜져도 본편으로 시작하고, 던전은 목록의 `session`으로 이어한다.
  - 하던 중 주가 바뀌면 `move`는 `ok:false`, `reason`, 새 `dungeon`, 그 판의 `result`를 준다. 화면은 결과 카드로 끝낸다.
  - 나가기는 `pause`(입장은 이미 썼고 이어할 수 있음), 그만하기는 층 화면의 `finish`.
  - 보기: `tools/game-page/dungeonruntest.js`의 가짜 코어가 이 모양 그대로다.
- **`result`:** `dungeonId`, `floor`, `cleared`, `ratioBp`, `received`, `first`. `received`에 `first`는 들어 있지 않다. 받은 것이 없으면 `{}`. 큰 수는 문자열.
- **새 시험**
  1. 열림(P): 최고 Lv 24 잠김, 25 열림. 초기화·동기화 뒤에도 열림. 백업파일 39/40, 조각 59/60, 데이터 79/80도 같게.
  2. 입장: 시작할 때 한 번만 줄어듦. 나갔다 이어하기는 안 줄어듦. 남은 입장 0이면 시작과 바로 받기 둘 다 거절.
  3. 못 깸: 층 보상 8개에 75% → 3개, 49.99% → 1개, 0% → `{}`. 그만하기도 같음. 처음 깬 선물은 안 줌.
  4. 깸: `received`는 층 보상, `first`는 그 층에서 평생 한 번. 바로 받기에는 `first` 없음.
  5. 같은 요청 두 번 → 한 번만 지급되고 같은 응답. 마지막 밀기와 그만하기가 겹침 → 하나만 인정.
  6. 월요일 UTC 0시: 하던 판은 끝난 것으로 치고 새 주 입장 3번. 앞 주 판으로 보상을 받을 수 없음.
  7. 판 도중 본편에서 ★을 떼거나 초기화해도 그 판의 덱은 그대로.
  8. 본편과 분리: 던전 밀기가 본편의 배터리·P·알림창·피버·미션·순위·난수를 바꾸지 않음.
  9. 저장: 던전 필드가 없는 옛 저장을 읽으면 빈 기록으로 시작. 판 도중 저장 → 불러오기 → 이어하기의 결과가 같음. 순위 제출 크기 한도(48KB) 안.
  10. 변이가 붙은 게임 앱은 변이한 종류의 던전에만 들어감. 앱 id가 겹치지 않음.
- **계산:** 던전을 넣은 5유형 × 시드 8개 × 84일. 첫 초기화·첫 동기화 날이 던전 없을 때와 같아야 한다. **순서가 바뀌었으니 앞의 50건은 그대로 쓰지 못한다.** 특히 두 가지를 본다.
  - P가 Lv 25에 열린다. P 3분은 진도를 들쭉날쭉하게 만들었다. 1.5분 이하부터 본다. 첫 초기화 날과 첫 동기화 날을 당기지 않아야 한다.
  - 백업파일이 Lv 40에 열린다. 원안과 7.5% 안을 견준다. 초기화 39~40번, 동기화 9~11번 범위(60분) 안이어야 한다.
  - 유형마다 네 던전이 열리는 날도 표로 낸다. 실제로 판을 밀어 보는 계산으로 층마다 깨는 비율을 낸다(지금까지는 깬다고 놓고 계산한 값이다).
- **통과:** 위 시험과 코어 시험 전부. `cd docs/balance && python3 x7-contract-check.py` 통과. 개발 서버의 `/api/meta`가 예시 JSON과 같은 모양.
- **문서와 예시:** `weekly-dungeon.md`의 개방 표, `jy-core-decisions.md`, `day-pacing.md`의 개방일 열, `x7-screen-example.json`과 검사(지금은 첫 던전이 데이터 25라고 못 박혀 있다)를 새 순서로 고친다. `dungeons`는 여는 순서대로 내려 준다. 화면은 받은 순서대로 그린다.
- **화면은 빈칸 덱을 받는다(12/28 밤 고침).** 고른 앱이 1개 이상이면 도전할 수 있고, 0개면 막고 앱 상점으로 보낸다.
- **넘길 것:** 커밋, 요청 이름과 인자, 예시 응답 3개(시작 직후, 깸, 못 깸). 하는 중 화면은 이미 있다. Claude가 진짜 응답으로 확인하고 앱을 잇는다.

### 4-3. X12 세트 남은 세부 · 4-1 뒤

[codex-set-check.md](../balance/codex-set-check.md)에서 숙련 고정, 덱 호환은 끝났다. 수다 84일은 Claude가 끝냈다(set-redesign.md). 다시 돌리지 않는다. 남은 것:

1. **방어 + 전화의 배터리.** 후반 저장으로 실제로 밀어서 하루에 배터리가 얼마나 더 차는지 잰다. 하루 밀기 수가 방어 없는 같은 덱보다 15% 넘게 늘면(Claude가 권하는 선) 줄이는 안을 하나 낸다. 바꾸기 전에 JY에게 묻는다.
2. **순위 다시 돌리기.** 주간전 빌린 덱 `Guard`에는 방어 앱 셋이 들어 있다. 새 방어 규칙으로 옛 기록을 다시 돌리면 점수가 달라지는지 시험을 하나 만든다.
3. **첫 초기화 레벨을 넣은 뒤** 네 세트 각각 시드 2개로 84일을 한 번만 확인한다.
4. **안 쓰는 옛 효과 지우기**는 1~3이 끝난 뒤에. 지우기 전에 옛 저장 읽기 시험을 먼저 둔다.

### 4-4. 에뮬레이터 시험 · 세 번 돌림, 남은 것은 X4뿐

> **3차 [52340140880](https://github.com/graviton94/donotdisturb/actions/runs/52340140880)(`672938ce`, 12/29 01:46~02:09 KST):** 앱 빌드, 스모크, X3, 첫 터치 밝음, **첫 터치 어두움 모두 통과.** X4만 실패. 답하기 전 우리 앱 이벤트는 0건이다. 동의 창은 63초를 더 기다려도 안 떴다. SDK는 창 내용을 다 읽었다고 남겼지만(`load_complete ok`) 그 웹뷰가 앱 창에 붙지 않았다(`attached: false`). 앱은 앞에 켜져 있었다. 원인은 모른다. **X4 원인 찾기는 Claude 몫이고, Codex가 할 일은 없다.** 다음 실행에는 시각과 오류 번호가 남는다.

JY가 허락한 세 번을 모두 썼다. 아래는 앞선 두 번의 기록이다. **다시 돌리려면 JY에게 묻는다. Codex는 아래 고침을 다시 하지 않는다.**

| 시험 | 1차 [52290985870](https://github.com/graviton94/donotdisturb/actions/runs/52290985870) (`42df9925`) | 2차 [52303916012](https://github.com/graviton94/donotdisturb/actions/runs/52303916012) (`6b56d11e`) |
|---|---|---|
| 앱 빌드, 스모크, X3 | 통과 | 통과 |
| 첫 터치 밝음 | GitHub 서버가 멈춰 돌지 않음 | **통과**(강화 5번, 첫 레벨업 카드, 메뉴 단추까지) |
| 첫 터치 어두움 | 실패: 첫 레벨업 카드 확인, 메뉴 단추 | 실패: 제목 화면에서 손짓이 끊김. 게임은 시작도 못 함 |
| X4 유럽 동의 | 실패: 화면에 없는 창의 단추를 누름 | 답하기 전 우리 앱 이벤트 **0건**(저장소를 직접 셈). 동의 창이 화면에 안 떠서 거절은 못 해 봄 |

2차 뒤에 고친 것(1번은 3차에서 확인, 2번은 창이 여전히 안 뜸):
1. **첫 터치:** 손짓이 끊겼거나 안 왔으면(`pointerup` 없음) 다시 민다. 끝까지 민 손짓이 두 번 왔는데도 시작하지 않으면 실패다. 최대 5번. 같은 자리 밀기는 앞선 기록에서 모두 통과했다.
2. **X4:** 창을 60초까지 기다린다. 그래도 없으면 웹뷰 상태, 앱 창, 광고·동의 기록을 남긴다. 늦게 뜨는 것인지 앱이 못 띄우는 것인지 아직 모른다. 앱 문제면 Claude가 고친다.

- **시험 도구를 고칠 때마다:** `python3 scripts/test-dnd-emulator.py`, `python3 scripts/test-dnd-evidence.py`, `SMOKE_PLAYWRIGHT=playwright node scripts/test-fresh-ceremony.cjs`. 12/28 저녁에 Claude가 세 개 모두 돌려 통과했다. 오늘 화면의 버튼 색과 모양이 바뀌었다. 시험이 누르는 `#cf-ok`·`#cf-no`·`#ret-ok`·`#chres-ok`·`#bp-no`·`#appd-x`·`.l3-ok`는 그대로 있다. **색 이름(`.gold`, `.green`)이나 `.dbtn`으로 버튼을 찾지 않는다.**
- **다음 실행에서 보는 것:** X4. 나머지는 통과했다([표](codex-tasks.md)).
- **X5 준비:** `python3 scripts/plan-dnd-smoke.py`의 Android 8·13·16을 다음 실행에 넣을 수 있게 해 둔다.
- **통과:** X3는 표의 여섯 줄 모두. X4는 동의 전에 우리 앱이 보낸 이벤트 0건(누가 보냈는지 모르는 것은 통과로 치지 않는다). 첫 터치는 두 화면 모두 "강화 5번"까지. 실패하면 화면 그림과 로그를 붙이고, 앱 문제면 Claude에게 넘긴다.

### 4-5. 기다리는 동안 할 수 있는 것

| ID | 할 일 | 읽을 곳 | 끝난 때 |
|---|---|---|---|
| X9-1 | 시즌 승급·강등을 코어의 순수 함수로. 순위표를 넣으면 다음 리그가 나옴. 게임에는 아직 잇지 않음 | api-changes.md "X9 사전 검토" | 동점이 경계에 걸침, 5명 미만, 새 사람, 안 한 사람, 두 번 정산 시험 통과 |
| X9-2 | 다음 이정표(`next`)를 읽기 전용 응답으로 | 같은 절 | 예시와 같은 모양, 넘은 목표는 건너뜀 |
| CORE-D | 저장·주 경계·아주 큰 수 회귀 시험 더하기 | `SaveRecoveryTest`, `TrustedClockTest`, `ResumeBoundaryTest` | 이미 있는 시험과 겹치지 않는 5개 |
| X6 | 1/4~1/10 재미 리뷰. 초안은 [codex-fun-review.md](../balance/codex-fun-review.md). 새 초기화 레벨로 첫 10분을 다시 보고 순위를 고친다 | `fun-review-claude.md`는 끝날 때까지 열지 않는다 | 5개 이내, 근거와 드는 일 |

X8 결제 기록표는 다 됐다. 실제 결제는 JY가 한다. X10은 2/15부터.

## 5. 돌리는 방법

```sh
# 코어 시험 전부 (지금 574개, 실패 0)
./gradlew -p core test

# 개발 서버. 브라우저에서 http://127.0.0.1:8765/index.html?lang=ko
./gradlew -p core installDist
core/build/install/notification-cleaner-core/bin/notification-cleaner-core serve 8765 app/src/main/assets/game
#   원하는 레벨: curl 'http://127.0.0.1:8765/api/cheat?level=40'
#   새 게임:    curl 'http://127.0.0.1:8765/api/new?seed=5'

# 84일 계산 (유형 5 × 시드 8은 몇 시간 걸린다. 나눠 돌리고, 끊기면 같은 폴더로 이어진다)
./gradlew -p tools/economy-sim installDist
SIM_LIVE_RULES=1 SIM_SCREEN_ONLY=1 SIM_GROWTH_V1=1 SIM_MILESTONES=1 \
  tools/economy-sim/build/install/economy-sim/bin/economy-sim launch-v1 ../out-x11 84 8 all Best
#   하루 12분 SIM_PACE=short · 60분 normal · 첫날 3시간 long

# 코어 응답을 바꾼 뒤: 화면·개발 서버·앱의 요청이 서로 맞는지
python3 tools/bridge_check.py

# 화면 시험 (Playwright 필요. 서버를 먼저 켠다)
cd tools/game-page   # 그림은 저장소 밖 폴더에 받는다
node dungeontest.js 8765 ../../../out-dungeon ko 390 844   # "dungeon ok"
node buttontest.js 8765 ../../../out-buttons ko early      # "buttons ok"
```

- 코어가 새로 내려 주는 **글자나 앱·효과 id**가 생기면 `python3 tools/game-page/i18n/core_catalog.py`가 필요하다. Claude가 돌리니 생겼다고만 적는다.
- `app/src/main/assets/game`은 만들어진 결과물이다. 손으로 고치지 않는다. 합칠 때 충돌하면 Claude 쪽을 고르고 알려 준다.
- 최신 Java에만 있는 함수를 쓰지 않는다. Android 12 이하에서 게임이 열리지 않은 적이 있다(`OldPhoneTest`가 지킨다).

## 6. 끝날 때마다 넘기는 모양

#donotdisturb 오늘 스레드에 답글로, 그리고 Control Room의 D-1228-DT1에.

```
[Codex][과제 ID][완료/검토/막힘] 커밋
바꾼 것: 파일과 한 줄 설명
시험: 돌린 명령과 결과 숫자
안 한 시험: 있으면 전부
Claude가 할 것: 필드 이름, 요청 이름, 예시 응답이 있는 곳
JY가 정할 것: 있으면 질문 하나와 추천 하나
```

막히면 기다리지 말고 4-5로 넘어간다. 같은 계산을 두 번 돌리지 않는다.

## 7. Claude가 이어받는 것

- 던전 앱 연결(`GameBridge.kt`)과 진짜 응답으로 확인: 12/29에 끝냈다. 폰 확인은 아직이다.
- 첫 초기화 레벨이 바뀐 뒤 첫날 안내와 메뉴가 열리는 때.
- 승급·강등의 서버와 화면: X9-1 규칙이 오면 시작.
- 코어 커밋 검토와 합치기.
