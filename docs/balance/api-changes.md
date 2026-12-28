# 화면 계약

## 12/29 첫 초기화 (X11)

state.resetLevel은 계정별 여는 레벨이다. 초기화 이력과 동기화가 모두 없을 때만 22, 이후 19다. 패널 canReset과 resetProgress, 복귀와 레벨업 안내는 이 값을 따른다. 규칙의 resetLevel은 백업파일의 Lv19 기준과 반복 초기화·반복 동기화의 하한이다. 첫 회차 도우미·보정은 기존 Lv19에서 끝나게 유지해 별도의 P 인플레이션을 피했다. 19~21에서 파일이 계산되어도 초기화 버튼을 여는 신호로 쓰지 않는다. 400회 권유는 폐기했다.

## 12/28 기초 세트 4개: 효과 하나씩 (JY 결정, X12)
- `deckSynergies[].unit`·`starPlans[].unit`: 방어 `guardNeed`(4/3, 필요한 막은 수), 점화 `feverPermille`(1000/3000), 연쇄 `burstPermille`(250/750), 수다 `replyCount`(1/2). `value`는 숙련까지 더한 값.
- `relay`는 이제 **수다**(sms·reddit·chat). id는 그대로.
- `state.setPlay`: 방어가 켜졌을 때만 `{"guardCount":1,"guardNeed":3}`, 아니면 `{}`. 예전 `guardWait`·`guardRecovery`·`feverExtraMs`·`forecastSteps`·`followPermille`·`cascadeReady`는 안 옴.
- swipe `effectSources`(`kind:"set"`): 방어 `{"id":"firewall","refundedCells":1}`(배터리가 찬 때만), 점화·연쇄 `addedBeforeScaleP`(그 효과가 더한 P), 수다 `unit`·`value`. `setFired`는 전과 같음.
- `activeCounterBp`, `starCombinations[].counterBp`, `ignitionExtraMs`는 안 옴.
- `starPlans[].mastery`: 비율인 점화·연쇄에만 있음.

## X7 · 격리 개발 서버만 활성

DND_DUNGEON_TEST=1로 로컬 serve를 시작하고 저장 경로와 초기 저장을 생략한다. 기본은 꺼져 있다. meta.dungeon은 열린 던전이 있어야 내려간다. /api/dungeon?op=... 에 dungeonId와 직전 revision을 보낸다. saveDeck(ids 쉼표 구분), autoDeck, start(floor), move(sessionId,id), pause(sessionId), resume(sessionId), finish(sessionId), sweep(floor). 직전 요청과 인자가 같으면 응답 재사용, 더 오래된 revision은 거부한다. 별도 requestId는 필수가 아니다. 받은 최신 목록으로 revision을 갱신한다.

[실제 개발 서버 응답 발췌](x7-dev-responses.json)는 각자 새 합성 저장으로 시작·성공·실패를 캡처한 것이다. 본편 수입률이 0이라 지급이 없다. state.dungeonRun의 earnedP·goalP는 문자열이다. 성공 또는 실패 마지막 move에도 state.dungeonRun과 result를 같이 주고 이후 snapshot은 본편이다. pause와 프로세스 복귀도 본편부터 시작한다. 구주 요청은 week, 낡은 요청은 revision. 첫 보상은 조각·데이터 1개만 시험 중이고 일반 지급과 분리한다. 화면용 P 예시와 데이터 단독 정산 예시의 재화가 다르다.

### Claude 화면용 합성 예시

[결정과 후보 구분](weekly-dungeon.md). 숫자는 연동 예시이고 실제 지급값이나 실행 API가 아니다. list, saveDeck, autoDeck, start, move, pause, resume, finish, sweep을 분리한다. 목록의 던전 하나와 층 하나만 발췌했다. 별·변이는 입장 시점 값으로 고정하는 안이다. 금액은 10진 문자열, ratioBp는 만분율. result는 종료 응답 예시다.

currentLevel=0은 이번 회차 미보유다. eligibleApps의 앱별 peak·currentLevel·stars·mutation과 selectedIds를 조합한다. 예를 들어 현재 장착한 변이는 {"grade":1,"category":"Media","synergyActive":true}로 표현한다. 이번 주 종류 허용 여부와 시너지가 실제 켜지는 조건을 분리한다.

[독립 JSON 예시](x7-screen-example.json)는 층별 CSV 원안 기준 발췌본이다. partialList는 문서용 생략 표시다. 전체 응답에서는 후보 전부를 내리고, session.snapshot은 중단 시에도 유지한다. baseCounts에 현재 변이 후보를 더하지 않는다.

최고 도달 레벨로 unlocked를 결정한다. unlockLevel은 잠긴 카드에 표시한다. 5칸 충족 여부는 잠금과 무관하다. categories는 이 계정에 적용할 주간 종류다. entriesLeft는 start 성공 때 이미 차감한 수다. 실패·포기도 result.dungeonId, received, first를 받으며 빈 값은 {}이다. first는 received에 미포함이다. [독립 종료 사례](x7-results.json)는 각각 3회에서 1회 사용한 예다. 아래 목록은 직전 성공과 현재 중단으로 2회 사용했다. start/resume/move의 보드는 일일 도전 응답 재사용 예정이며 아직 연결하지 않았다.

```json
{
  "weekId": "2026-W53",
  "nextResetUtc": "2027-01-04T00:00:00Z",
  "revision": 14,
  "dungeons": [
    {
      "dungeonId": "p",
      "unlocked": true,
      "eligibility": {
        "reason": "ready",
        "baseCounts": {
          "Work": 6,
          "Daily": 6,
          "Social": 4,
          "Media": 6,
          "Money": 3
        },
        "policy": "highestLevel",
        "mutationCountsTowardUnlock": false,
        "highestLevel": 36
      },
      "categories": [
        "Work",
        "Daily"
      ],
      "entriesLeft": 1,
      "entriesTotal": 3,
      "floorCount": 20,
      "bestEver": 5,
      "floors": [
        {
          "floor": 5,
          "goalP": "7943282348",
          "recommendedPower": 9900,
          "gate": true,
          "reward": {
            "p": "8"
          },
          "weeklyCleared": true,
          "claimedFirst": true,
          "canSweep": true
        }
      ],
      "deck": {
        "slots": 5,
        "eligibleApps": [
          {
            "id": "alarm",
            "peak": 9,
            "stars": 0,
            "mutation": null,
            "currentLevel": 1,
            "baseCategory": "Work"
          },
          {
            "id": "memo",
            "peak": 10,
            "stars": 1,
            "mutation": null,
            "currentLevel": 8,
            "baseCategory": "Work"
          },
          {
            "id": "flash",
            "peak": 3,
            "stars": 0,
            "mutation": null,
            "currentLevel": 0,
            "baseCategory": "Daily"
          },
          {
            "id": "recorder",
            "peak": 6,
            "stars": 0,
            "mutation": null,
            "currentLevel": 0,
            "baseCategory": "Daily"
          },
          {
            "id": "weather",
            "peak": 4,
            "stars": 0,
            "mutation": null,
            "currentLevel": 2,
            "baseCategory": "Daily"
          },
          {
            "id": "settings",
            "peak": 12,
            "currentLevel": 3,
            "stars": 0,
            "mutation": null,
            "baseCategory": "Daily"
          },
          {
            "id": "game_monster",
            "peak": 100,
            "currentLevel": 0,
            "stars": 5,
            "mutation": {
              "grade": 1,
              "category": "Daily",
              "synergyActive": false
            },
            "baseCategory": "Game"
          }
        ],
        "autoDeck": [
          "alarm",
          "memo",
          "flash",
          "recorder",
          "weather"
        ],
        "power": 11500,
        "synergyKinds": [
          "Daily"
        ],
        "selectedIds": [
          "alarm",
          "memo",
          "flash",
          "recorder",
          "weather"
        ],
        "partialList": true
      },
      "session": {
        "sessionId": "example",
        "floor": 6,
        "status": "paused",
        "movesTotal": 10,
        "movesLeft": 3,
        "earnedP": "78000000000",
        "goalP": "177827941004",
        "canResume": true,
        "entryRevision": 13,
        "snapshot": [
          {
            "id": "alarm",
            "peak": 9,
            "stars": 0,
            "mutation": null
          },
          {
            "id": "memo",
            "peak": 10,
            "stars": 1,
            "mutation": null
          },
          {
            "id": "flash",
            "peak": 3,
            "stars": 0,
            "mutation": null
          },
          {
            "id": "recorder",
            "peak": 6,
            "stars": 0,
            "mutation": null
          },
          {
            "id": "weather",
            "peak": 4,
            "stars": 0,
            "mutation": null
          }
        ]
      },
      "unlockLevel": 25
    }
  ],
  "result": {
    "sessionId": "previous",
    "floor": 5,
    "cleared": true,
    "ratioBp": 10000,
    "received": {
      "p": "8"
    },
    "dungeonId": "p",
    "first": {},
    "status": "clear"
  },
  "exampleOnly": true
}
```

## X9 사전 검토 · 시즌과 목표 (순수 함수만)

SeasonPreview.settle은 한 시즌·한 리그의 사용자별 Standing(league,score)과 revision, final, 직전 결과, closed를 받아 원래 리그·다음 리그·사유를 돌려준다. 점수 null은 미참여다. closed는 다음 시즌 개시 이후로 이전 결과를 유지한다. SeasonPreview.next(power)는 아래 next 객체 또는 null을 돌려준다. 실제 공식 리그 전환·보상·서버 정산·화면 응답에는 연결하지 않았다.

현행 Ranked.kt의 RankLeague는 주 첫 유효 기록의 성장 점수로 고정한다. 아래는 Claude 화면·서버 설계용 후보이며 JY 결정 전 사용하지 않는다. 숫자는 합성 예시다.

- 시즌은 월요일 UTC 00시부터 7일 동안 [시작, 종료). 서버 수신 시각 기준으로 마감 이후 이전 시즌 요청은 거절한다. 유효한 개인 최고점의 최종 내림차순 공동 순위만 사용한다. 참여자 N명 중 상하 각 floor(N/5)명 한 칸 이동, 5명 미만 유지. 동점 묶음 전체가 해당 구간 안에 들어와야 이동한다. 예컨대 10명 중 2~3위 동점과 8~9위 동점은 유지한다. 신규는 0에서 유효 기록이 있으면 동일 규칙, 미참여는 모수에서 제외하고 유지. 0~999로 제한한다. 미확정이면 nextLeague=null. 사용자·시즌당 한 행에 revision을 비교해 같은 정산은 무시하고 정정 시 원래 league에서 다시 계산해 교체한다. 다음 시즌이 시작된 뒤의 정정은 별도 검토로 남기고 진행 중 리그를 바꾸지 않는다.
- next는 순위와 독립인 첫 미달 성장 목표다. current와 target은 같은 unit의 10진 문자열, remaining=max(0,target-current). 넘어선 문턱은 건너뛰고 끝이면 next=null. 21500은 현행 이름 있는 리그 경계이며 새 승급 조건이 아니다.

```json
{
  "season": {
    "seasonId": "s1",
    "startUtc": "2026-12-21T00:00:00Z",
    "endUtc": "2026-12-28T00:00:00Z",
    "league": 2,
    "participants": 10,
    "rank": 2,
    "tieLast": 3,
    "finalScore": "8400",
    "final": true,
    "nextLeague": 2,
    "reason": "tieAcrossCut",
    "revision": 2
  },
  "next": {
    "id": "power21500",
    "unit": "power",
    "current": "21260",
    "target": "21500",
    "remaining": "240"
  }
}
```


## 12/27 연쇄 목표 번수가 동기화에 따라 줄어듦 (JY 결정 D9)
- `lateChainGoal.requiredMoves`: 동기화 1~4번 200, 5번 150, 6번 100, 7번부터 50. `lateChainStep.requiredMoves`도 같음.
- `lateChainGoal.requiredMovesAfterSync`(새 필드): 다음 동기화 뒤의 번수. 줄지 않으면 안 옴. 화면은 초록 칩 "동기화하면 N번".
- `RuleSet.lateChainGoalFrom`을 없애고(늘 90) `lateChainGoalSyncs`를 넣음.
- 첫 동기화 전, 초기화 4번 전에 산 앱은 Lv 55까지만 채워서 시작.
- 까닭과 84일 계산: [late-growth-edition.md](late-growth-edition.md).

## 12/25 메달까지 넣은 84일 계산
- 5유형 × 2계정(`tools/economy-sim`). 이전 계산에는 앱 메달이 빠져 있었음(계산기 순서 오류, 게임은 정상). 고친 뒤 84일째 성장 점수는 이전과 -0.7~+3.2%: 무과금 28,978·29,435, 광고 29,021·29,442, 패스 29,464·29,872, 월 3만 30,155·30,875, 월 10만 30,580·30,949.
- 메달(첫 계정): 무과금 7일 27, 28일 71, 56일 133, 84일 167. 유형 차이는 작음.
- 무과금이 84일 동안 받는 데이터 약 7,100, 거의 다 씀(남은 것 10~300). 별은 무과금 47, 패스 59, 월 10만 81.
- `functions/growth_limits.json`을 이 계산(10계정)으로 바꿈. 서버에는 다음 배포 때 올라감(지금은 지켜보기만 하는 설정).

## 12/25 결제는 서버가 확인, 환불은 거둬들임
- `purchase` 답 `reason`에 `checking`(서버가 아직 확인 못 함. 확인되면 `onPurchase`로 옴), `other`(다른 계정의 구매), `offline`. 늦게 `other`가 `onPurchase`로 올 수도 있음.
- `window.onRefund(n)`: 환불된 구매 n건을 되돌린 뒤. 코어는 `refundPurchases(claims)`(받은 데이터·강화권·쿠폰을 되돌리고, 데이터는 음수가 될 수 있음), `refundable`(물어볼 것이 있나).
- 데이터가 음수여도 모든 화면이 열리고 데이터로 사는 것만 막힘.
- 서버: `verifyPlayPurchase`는 확인과 장부만. `finishPlayDelivery`, `readCloudSave`, `writeCloudSave` 없앰. `adoptGuest`(익명으로 산 것을 로그인한 계정으로) 추가.

## 12/25 순위판은 요약 문서 하나
- 서버가 제출 때마다 `weekly/{판}/tops/{리그}`(기록판은 `all`)에 상위 50명·인원·점수 칸별 인원을 적음. 폰은 이것과 자기 기록만 읽음.
- `rankTop`·`rankGained`의 모양은 그대로. 50위 밖이면 `mine.about: true`이고 순위는 어림(`RankPage.place`), `next`는 목록의 마지막 사람, `below` 없음. 화면은 "약 N위".

## 12/25 첫 클라우드 동기화를 둘째 주로
- `growthV1`의 `v3FirstSyncMinDays` 21 → 12, 첫 동기화는 `syncStallBlockers`를 보지 않음. Lv 58·초기화 3회와 반복 동기화 규칙(3일, 정체)은 그대로.
- `panel.syncLevel`은 이제 `syncEntryLevel`(첫 번째 58, 그 뒤 19). 전에는 쓰이지 않는 75가 화면에 나왔음.
- `telemetry.syncGate.waitDays`: 날짜 때문에 닫혀 있을 때 남은 날. 화면은 레벨 / 남은 날 / 아직 크는 중 가운데 하나를 말함.
- `panel.everResets`: 계정 전체의 초기화 횟수. `resets`는 동기화마다 0이 되므로 초보 판정·앱 잠금 표시·내 기록은 이 값을 씀. 초기화로 얻은 프로필 사진도 동기화 뒤에 남음.
- `resetProgress.sync`: 동기화가 이득인 때 true. 목표 칩과 강화 창이 초기화 대신 동기화를 가리킴.
- 84일 계산(5유형 × 4계정): 첫 동기화가 28일 이후 → 14일 전후, 28일까지 2~3번. 성장 점수는 무과금 21일 22,619·23,015 → 20,249·20,895, 28일 22,619·23,015 → 21,845·22,400, 42일 24,155·24,246 → 24,564·24,887, 84일 28,777·29,202 → 28,735·29,054. 100달러 84일 29,677·29,621 → 31,131·30,765. 21~28일에 성장이 0이던 구간이 없어짐. 리그 경계는 그대로 두어도 기준 안.
- 동기화 직후 배터리는 이전 최대치만큼 채워 시작(최대치 자체는 백업 상점과 함께 처음으로). 다시 돌린 84일 계산에서 성장 차이 없음.
- `functions/growth_limits.json`을 이 계산으로 채움(`opened`는 공개일을 정할 때).

## 12/25 두 저장 중 하나를 고를 때 산 것이 따라옴
- `Account.receipts`(영수증 → `Receipt(product, data, owner)`): 한 번 사는 상품을 받을 때 적음. 울트라 꾸미기는 `ultra_look`.
- `WebSession.carryPurchases(버린 저장, uid, now)`: 고른 저장에 없는 영수증만 그때 받은 데이터 그대로 한 번 지급. 쓴 데이터도 다시 줌(쓴 결과가 버린 저장과 함께 사라지므로).
- `ownPurchases(uid)`: 클라우드에 올릴 때마다 영수증에 계정 지문을 적음. 다른 계정의 것은 따라가지 않아, 로그인만 바꿔 나눠 갖지 못함. 계정을 지우면 풀림.
- 패스는 적지 않음. 저장을 바꾼 뒤 `billing.restore()`가 Play에 다시 물음. 이미 끝난 달의 즉시 데이터는 되살리지 않음.

## 12/25 앱 메달, 출석 봐주기, 울트라 전용 꾸미기, 패스 안내
- `AppMedals`(AppMedals.kt): 본판에서 앱이 터진 횟수로 메달. 50·300·1,000·3,000번, 그 뒤 3,000번마다 별. 받는 것은 조각 1·1·2·3(별은 1)과 데이터 0·0·10·30, 딴 순간 바로 지급. 세기에는 영향 없음.
  - 14일째 계정에서 밀기 60번에 68번 터짐. 하루 250번 민다고 놓고(배터리 66칸, 1분에 한 칸, 네 번 접속 기준의 어림값) 덱 8개로 나누면 앱 하나가 은 9일, 금 한 달, 별메달 석 달쯤. 84일 계산은 `WebSession`을 거치지 않아 이 보상이 빠져 있음(덱 전체가 금까지 데이터 80, 별메달까지 320).
  - 저장 `Account.appBursts`, `panel.book.medals[앱]`(`now`,`tier`,`goal`,`from`,`pieces`,`data`), `book.medalCount`, 밀기 답 `appMedals`.
- 출석: 하루 빠지면 7일에 한 번은 이어짐(`GRACE_EVERY`, `Account.graceDay`). 빠진 날 보상은 없고 이틀 연속은 1일차부터. `bm.graceNow`는 어제를 봐준 날 true.
- 울트라: 사면 테두리 `ultra`와 터짐 효과 `ultra_burst`를 받고 끝나도 남음. 서버 `social.py`는 `ultra` 테두리를 확인 없이 받음(힘과 무관, 영수증 확인을 붙일 때 함께).
- `reconcilePlayPass(…, renews)`와 `bm.passRenews`: Play의 자동 갱신 여부. 끝나는 안내와 결제 예고를 가르는 값.

## 12/25 주간전 5분, 참여 보상
- `Contest.RUN_MS`와 서버 `CONTEST_MS`: 15분 → 5분(300,000). `contestStart`의 `week_close`도 5분 기준.
- `RunPay`(RunPay.kt): 주간전은 하루 한 번 분당 수입 × 8분, 일일 도전은 × 4분. 레벨은 최대 1 오름. 수치와 까닭은 lent-decks.md "역할과 보상".
- `meta.contest`: `payP`/`payPShort`(오늘 남은 보상), `payLeft`(남은 몫 0~1000, 0이면 받음), `payGoals`(다 밀면 완료될 오늘 목표 id). `meta.dailyPayP`/`dailyPayPShort`/`dailyPayLeft`.
- `contestEnd`·`challengeEnd` 답에 `paidP`/`paidPShort`, `paidGoals`(이번에 완료된 목표 id). 연습도 그날 첫 판이면 받음.
- 도전 중 밀기·펑·스팸·연쇄·피버가 업적과 목표에 셈(주간전 하루 3판, 일일 도전 2판까지). P·레벨·분당 수입은 넘어오지 않음.
- 주간전 2~3판째는 첫 판의 1/5(`Run.again` 200‰). 이때 `contest.payLeft`는 0, `payP`는 1/5 값. 연습은 0.
- `deckPower`·`deckPreview.power`·`deckPowerDelta`는 첫 회차 수입 보너스를 뺀 값(Lv 19에서 덱이 약해진 것처럼 보이던 것). 추천 계산은 그대로.
- 저장: `Account.runPayDay`, `runPaid`, `runCount`.
- **금액 기준 보강(같은 날, 3라운드 플레이).** `earnRate`는 180번 평균이라 초기화 직후나 첫 회차처럼 수입이 뛰는 때에 한참 뒤처짐(Lv 17에서 참여 보상이 본판 10번 밀기의 13%). `GameState.swipePace`(최근 30번 평균, 모든 수입 포함, 피버·부스트 제외)를 더해 `max(8분어치, 30번어치)`(일일 `max(4분, 15번)`)를 줌. 한도는 +1레벨 그대로, 이미 가 본 레벨로 다시 오르는 중이면 `bestLevel`까지 최대 +3레벨. 첫 회차에서 본판 10번 대비 0.3~6배(씨앗 3개). 84일 모의 계산은 아래 값과 7·14·28일이 같음(그 계정들은 한도와 8분어치가 먼저 걸림).
- `meta.contest`·일일 도전 `nowPower`: `kept`일 때 이번 회차만의 성장 점수. 화면은 "최고 성장 점수"와 나란히 보여 줌.
- `buyBackupAll`: 아직 없는 강화를 싼 순서로 하나씩, 그다음 가장 싼 것부터. 첫 초기화의 10개로 네 가지를 하나씩 삼.
- 84일 모의 계산(6계정, Lv 13부터 주간전 30번 + 일일 도전 20번을 매일 다 함, 성장 점수): 무과금 5일 6,549 → 7,722, 7일 8,068 → 9,384, 14일 18,969 → 20,442, 28일 22,300 → 23,015, 84일 28,189 → 28,541. 처음 2주는 하루 이틀 앞서고 뒤로 갈수록 차이가 줄어듦. 광고 보는 사람은 7일 14,406 → 15,764, 월 10만 원은 7일 ±3% 안. 무과금 7일이 광고 보는 사람 7일(14,406)보다 한참 아래라 8분/4분 유지. 리그 경계도 그대로(첫 리그 2일 안에 벗어남, 무과금이 한 리그에 가장 오래 12일).
  - 첫 측정은 Lv 13 전에 한 번 확인하고 끝나 초반 지급이 빠져 있었음. 고쳐서 다시 잰 값이 위의 값.

## 12/25 덱 빈칸과 목표가 사실만 말함
- `deckOffer.freePermille`: 다음 빈칸에 넣었을 때의 덱 파워 변화. `permille`은 가장 좋은 자리(바꾸기 포함)의 값이라 둘이 다를 수 있음. 빈칸이 없으면 없음.
- `snapshot.shopApps[].helps`: 산 순간 덱이 세지는 앱인지. 목표 칩은 `helps`인 앱만 가리키고, 없으면 "다음 앱 Lv N".
- `shopApps` 순서: 지금 살 수 있고 덱이 바로 세지는 앱이 맨 앞(오르는 폭이 큰 순), 그다음 예전 순서. 상점 큰 카드와 목표 칩도 같은 앱을 가리킴. 매일 10분 플레이어가 ▼16% 앱과 ▲1.9% 앱을 추천받은 문제(▲40% 앱이 따로 있었음).
- `firstRunPace`: 20·26·32·42·55·70·85·100·114·128번(예전 25·32·39·45·58·72·86·100·114·128). Lv 11에서 20번 멈추던 구간을 줄임.

## 12/24 새 앱은 평균 레벨로, 첫 초기화 목표
- `RuleSet.firstRunCatchUp` → `deckCatchUp`: 모든 회차에서, 가진 앱 중 레벨이 높은 순으로 덱 칸 수만큼의 평균 레벨로 시작. `startLevel`에 그대로 보임.
- `snapshot.firstResetPermille`(0~999): 첫 초기화 전 마지막 네 레벨에서만 있음.
- `contestStart(now, practice)`: 연습은 같은 주의 다른 판. 순위 도전 판을 연습으로 외울 수 없음. 폰에서는 순위 도전이 열려 있지 않으면 늘 연습.
- `Engine.shopOrder`: 두 번째 회차부터도 싼 여섯 개 중 바로 덱이 세지는 앱이 앞.
- `firstRunLatePermille` 4000 → 6000, `firstRunPace` 끝 148 → 128. `RankLeague` 경계 새로 잼(league-power.md).

## 12-24 주간전 "두 수 작전" → "빌린 덱"
- 주제 순서가 4주 한 바퀴: 빌린 덱 → 스팸 뒤집기 → 빌린 덱 → 피버 폭주. `ContestTheme.Plan` 삭제, `Deck`("deck") 추가.
- `LentDeck`: guard·pair·map·clock·copy 다섯 덱이 차례로 나옴(10주 한 바퀴). 모두 ★5, 앱 레벨 100, Lv 130, 그 밖의 성장 없음. 계정과 관계없이 판이 똑같음. 성장 점수(`power`)는 자기 덱에서 옴.
- 점수: 한 번에 이어 터진 n번째마다 n×10. `parts`는 `burst`(10점씩)와 `chain`(그 위로 더 받은 것).
- `meta.contest`와 도전 중 `snapshot.contest`에 `lentDeck`(빌린 덱 주에만). `meta.contest.tricks`: 연쇄를 만드는 앱 id. 그 주의 `kinds`는 `stars` 5, `unlockLevel`이 붙고, 없는 앱은 `lent: true`.
- 측정과 덱을 고른 근거: `docs/balance/lent-decks.md`
- `snapshot.nextPattern`: 앱 효과가 이미 불러 둔 다음 줄(최대 5). 있으면 `nextRefill`은 비고, 화면은 이 앱들을 띠에 그림.


## 12/25 초기화까지 남은 길
- `snapshot.resetProgress {permille, suggested}`(본판, 초기화 레벨부터): 첫 백업파일이 나오는 P까지 얼마나 왔는지. 파일이 나오면 1000. 화면은 살 만한 앱이 없을 때 목표 칩으로 "초기화 41%" → "초기화 +20", `suggested`면 초록색.
- `resetProgress.suggested`: 이번 회차에 무엇을 사는 것보다 초기화가 나을 때(`Engine.resetFirst`: 첫 초기화가 열림 · 회차가 느려짐 · 받을 파일 ≥ 지금까지 번 파일의 절반). 이때 `nextActions`의 `reset`이 앞에 오고 `bestUpgrade`는 null.
- `nextActions`의 앱 구매는 덱 자리가 비었거나 바로 세지는 앱, 또는 직접 고른 목표일 때만. 강화·PRO는 다음 앱을 늦추지 않는 것만(`ActionForecast.delaysApp`).
- `panel.resetBuys [{id,n}]`: 지금 초기화하면 바로 살 백업 강화(첫 회차에는 없음).
- `upgradeN n=all`은 다음 앱(`wantedApp`) 값을 지킴. `panel.upgradeAll.savingFor`: 지킬 것 때문에 살 게 없을 때 그 앱. 시뮬레이터의 `upgradeAll`은 그대로.
- `buy app=again equip=1`: 전에 가졌던 앱을 한 번에(답에 `bought`). `panel.rebuy {apps, cost}`: 두 개 이상일 때만.
- `panel.deckBest {apps, permille}`: 지금 덱보다 0.5% 이상 센 덱이 있을 때만. 지금 덱과 센 앱 두 곳에서 출발해 하나씩 바꾸고 빼며 찾음. 세트와 변이는 안 깨뜨림.
- `boardGoal`은 피버 중의 무료 밀기로도 셈(전에는 안 세서 "3연쇄 9/14"가 멈춘 것처럼 보였음).
- 개발 서버 `refill`: 배터리만 채움. `cheat`는 레벨을 다시 쓰므로 플레이 시험에 쓰지 말 것.

## 12/25 두 번째 회차의 벽
- **옛 기록을 일찍 넘음.** 재생 바닥이 옛 벽 위로 한 레벨 올라서는 때가 늘 "지난 회차 시간의 90%"였음 → 첫 초기화 뒤 60%, 두 번째 70%, 세 번째 80%, 그다음부터 90%(`Engine.passWallAt`). 2회차 Lv 19에 머문 밀기 22~45번 → 4~23번, 2회차 전체 48~83번 → 34~67번(추천을 따르는 가상 플레이어 두 종류 × 씨앗 5개).
- 84일 모의 계산(6종 × 씨앗 1~2, 참여 보상 포함, 참여 보상이 없던 때와 비교): 무과금 7일 7,896·8,068 → 9,967·10,343, 28일 23,012·22,300 → 23,074·23,178, 84일 28,498·28,189 → 28,987·28,544. 유료 계정은 참여 보상만 있을 때와 거의 같음.
- `levelUp.again`: 이미 가 본 레벨로 다시 오르는 중. `levelUp.unlocks[].seen`: 앞 회차에서 이미 열렸던 것(PRO 제외). 화면은 `again`이면 작은 띠만, 큰 창에서는 `seen`을 뺌.
- `resetAdvice.expectedSpeedupPermille`은 회차 전체가 아니라 **지금 레벨까지 다시 오르는** 속도. 문구를 "Lv N까지 다시 오르는 속도"로 바꿈.

## 12-24 첫 초기화 뒤 속도, 강화 추천
- `RuleSet.replayShapePermille`(growthV1 300): 옛 벽까지의 레벨 바닥이 시간에 비례하지 않고 앞에 몰림. 벽까지의 시간은 그대로
- 시작 자금은 초기화 직후(`runEarned == 0`)에 사면 그 회차 지갑에 바로 들어옴
- `bestUpgrade.kind`에 `"pro"`가 올 수 있음(`buyPro`로 삼)
- 쓰지 않던 `firstRunTier2PricePermille`, `firstRunRankPricePermille` 삭제. `RuleSet` 생성자가 JVM 한도 255칸에 닿음: 새 규칙을 더 넣으려면 묶음 클래스로 나눠야 함

## 12/24 재평가 뒤 (화면 세션)
- `deckOffer`에 `joinLevel`, `joinBy`, `joinCost(+Short)`, `canJoin`: 지금은 ▼지만 몇 레벨이면 ▲가 되는지, 그 값. ▲이거나 50레벨 안에 안 되면 없음.
- `shopApps`와 `goalApp`의 순서: 첫 회차에는 "값 + ▲까지의 강화 값", 그 뒤는 값.
- `bm.ads[Battery].cells`, `passDaysLeft`·`speedDaysLeft`는 올림(산 날 30).
- `RuleSet.firstRunLatePermille`, `RankLeague` 경계(league-power.md).
- `WebSession.releaseWeeklyAccount(uid)`: 계정을 지운 뒤 호스트가 부름.

## 덱 자리 보너스, 프로필·친구 (12/24)

- **덱 자리 보너스**(`RuleSet.deckFourthPermille` 250, `deckSlotPermille` 150): 네 번째 앱은 밀기 수입 +25%, 그 뒤로는 하나마다 +15%. 같은 레벨이면 3개 덱이 가장 세던 것(4개 81%, 5개 81%, 8개 61%, 10개 54%)을 뒤집어, 같은 레벨의 앱으로 덱을 넓히면 늘 이득이 되게 함. `panel.deckSizeBonusPermille`(지금 덱), `panel.deckFourthPermille`·`panel.deckSlotPermille`(빈 칸 하나의 값).
- **두 수 미리보기**(`RuleSet.planReachKinds`, 기본 6): 덱이 이만큼이면 두 수 기회를 한 칸 더 멀리 봄. 주간전은 5종이라 `RankedBuild.engine(kinds)`가 5로 낮춤. 안 그러면 "두 수 작전" 주에 30번 밀어도 기회가 거의 없음(20번에 0.4번 → 2~3번).
- `snapshot.look {picture, frame}`: 고른 사진과 테두리. 고른 적이 없으면 필드가 없음.
- `profile` → `{picture, frame, pictures[], frames[], …}`, `wearProfile(picture?, frame?)`, `buyPicture(id)`(데이터로 삼). 사진·테두리의 조건은 `Profile.kt` 한 곳.
- `settleSocial(day, taken, invited, welcomed)`: 서버의 답을 배터리로 바꿈. 폰만 부름(화면은 `social`). 하루 5명·1명당 3, 초대 10명까지 +10, 초대받은 사람 +30은 한 번.
- `social(do, …)`, `sendFeedback(kind, text)`: 폰을 거쳐 서버로 감. 답은 `window.onSocial`. 서버 규칙과 한도는 `docs/platform/server-design.md` 10장.
- `cheat?syncs=`는 개발 서버 전용.

## 주간전은 모두 앱 5종 (12/24)

- 주간전의 알림창에는 덱 크기와 상관없이 **앱이 5종**만 나옴. 종류가 적을수록 짝이 잘 맞아서, 앱 3종인 새 계정이 84일 키운 계정을 밀기 기록판에서 78~94% 이기던 문제(5종으로 맞추면 4~15%). 성장 점수(`power`)와 리그는 그대로 덱 전체로 셈.
- 고르는 순서: 덱에서 많이 버는 5종 → 모자라면 보관함에서 많이 버는 앱 → 그래도 모자라면 도감의 다음 앱을 레벨 1로 빌림(`Contest.kinds`).
- `meta.contest.kinds [{id, name, stars, lent?}]`(새 필드): 이번에 겨루는 5종. `lent`는 빌린 앱. `deck`은 예전처럼 내 덱 전체.
- 일일 도전은 바뀐 것 없음(덱 그대로). 순위 재생기는 같은 코어로 다시 만들어야 함.

## 폰 저장과 지급 (12/24)

화면이 부르는 이름과 인자는 그대로다. 폰(`GameBridge.kt`)과 코어 사이만 바뀌었다.

- **`grantPurchase(productId, receipt, now)` → `PurchaseUpdate {granted, settled}`**: 스토어 결제 지급은 이 함수 하나로 한다. 일일 도전·주간전 도중이나 판매 기간이 끝난 뒤 결제가 확정돼도 본 게임에 지급한다. `settled`가 참일 때만 폰이 저장하고 소비 처리한다. 감사 장면은 다음 `snapshot`에 온다.
- **`offline(awayMs, now, departedAt)`**, **`unpaidAway(awayMs, departedAt, now)`**: 떠난 시각 하나에 복귀 정산은 한 번. 정산 뒤 앱이 바로 꺼져도 같은 시간을 두 번 주지 않는다.
- **`Account.settledReturn {departedAt, at, paid}`**: 마지막 복귀 정산. 복귀 광고 2배 제안도 여기서 계산하므로 앱이 꺼져도 남는다. 광고를 받거나 초기화·동기화·새 정산을 하면 닫힌다.
- 도전이나 주간전이 열려 있을 때의 복귀 정산은 그 회차가 끝난 뒤 `onOfflineReady`로 온다.
- 세 곳(화면·개발 서버·폰)의 이름과 인자는 `python3 tools/bridge_check.py`가 비교한다.

## 연쇄 목표가 성장판에서 켜짐 · 아마좀 보너스 상한 (12/24, 사용자 승인)

- **연쇄 목표.** 클라우드 동기화를 한 번 이상 했고, 이번 회차 레벨이 Lv 90 이상이면서 지금까지의 최고 기록에 닿았고, 아직 안 열린 앱이 남아 있을 때만 켜짐. **한 번 밀어서 3번 이상 터지면** 1번으로 셈. 50번을 채우면 다음 레벨까지 모자란 P를 그 자리에서 한 번 받고 레벨이 오름. 그 전에 평소대로 레벨이 오르면 세던 횟수는 사라지고 새 레벨에서 0부터 다시 셈. 공장 초기화·동기화를 하면 사라짐. 도전·순위전·주간전에서는 세지도 주지도 않음. 숫자는 규칙에서 바뀔 수 있으니 화면은 아래 값을 그대로 쓸 것.
- **`lateChainGoal`**(`snapshot`, `swipe().state`): 켜져 있을 때만 옴.
  - 진행: `qualifyingMoves` / `requiredMoves`. 한 번 밀 때 필요한 터짐 수: `requiredPhysicalBursts`(3).
  - 여는 것: `nextLevel`(이번에 채우면 닿는 레벨), `app`(그 길 끝에 열리는 앱 id), `appUnlockLevel`(그 앱이 열리는 레벨). `nextLevel == appUnlockLevel`이면 이번 목표가 바로 그 앱을 엶.
  - 금액: `remainingP`(지금 모자란 P), `quotedP`(받을 수 있는 최대). `Short` 짝이 있음.
  - `qualifyingMoves == requiredMoves`인데 아직 남아 있으면 한 번 밀기 지급 한도에 걸린 것. 다음에 3번 이상 터질 때 받음.
- **`lateChainGoalOpensAt`**(새 필드): 목표가 꺼져 있지만 이 레벨에 닿으면 켜짐(초기화 뒤 최고 기록을 따라잡는 동안). 남은 앱이 없으면 안 옴. `lateChainGoal`과 함께 오지 않음.
- **`swipe().lateChainStep {app, level, qualifyingMoves, requiredMoves, done}`**(새 필드): 이번 밀기가 1번으로 세졌을 때만 옴. `done`이면 받고 레벨이 오른 것. 이때 `state.lateChainGoal`은 이미 다음 목표(0번)라서 채워진 막대는 이 값으로 그림.
- **`swipe().lateChainPaidP`**(그대로): 목표로 받은 P. `earned`에는 없고 `walletPaid`에는 있음. 레벨업 연출은 원래 `beats`의 `levelUp`으로 옴.
- **아마좀 보너스**는 그 터짐이 번 P의 40%까지만(별 효과는 그 위에 곱함). `earned`에 이미 들어 있음. Lv 94 전의 정해진 보너스는 그대로. `panel().timedIncomeRewards.megaCapPermille`(새 필드, 400)이 상한 비율이고, 옆의 `mega` 견적은 상한을 넣기 전 금액.

## 첫 공장 초기화 전 규칙 · 덱 세기가 장수를 셈 (12/24)

숫자와 근거는 `docs/balance/first-day.md`. 값은 모두 `RuleSet.growthV1()`에만 있음.

- **새 앱은 덱에서 가장 낮은 앱의 레벨로 시작**(첫 초기화 전까지). 사기 전 앱의 견적(`panel.apps[]`, `price`·`canBuy`가 오는 곳)에 `startLevel` 추가. 화면에 한 줄로 쓸 것: "새 앱은 덱에서 가장 낮은 앱과 같은 레벨로 시작해요". 초기화 뒤에는 1(앱스토어 카드가 있으면 2~3)로 옴.
- **첫 초기화 전에는 덱 최소가 3장.** `panel.minSlots`가 Lv 10 이후에도 3으로 옴. 넷째 앱부터는 늘 플레이어가 넣음. 초기화 뒤에는 예전 단계 그대로.
- **프로 버전이 첫 회차에 일찍 열림**: 알람 10, 날씨 11, 메모 12, 손전등 13, 계산기 14, 녹음기 15. `panel.apps[].proLevel`·`proPrice`는 그대로 읽으면 됨.
- **느린 손을 위한 최소 수입**(`firstRunPace`): 첫 회차에서 25번째 밀기부터 누적 P가 정해진 바닥보다 적으면 그 밀기가 바닥까지 채워 줌. 45번에 Lv 13, 165번에 Lv 19. 예전의 "42분부터 도와주기"를 대신함. 응답 모양은 같고 `earned`에 들어 있음. 순위전과 도전에는 없음.
- **`deckPower`·`deckOffer.permille`·`nextActions`·`deckPreview`가 덱 장수를 셈.** 종류가 많을수록 짝이 덜 맞아 실제로 덜 버는 만큼을 뺌(3장 1, 5장 0.61, 10장 0.40). 앱을 빼면 ▲가 될 수 있고 빈칸에 넣어도 ▼일 수 있음. 숫자의 크기가 예전보다 작아지므로 저장해 둔 값과 비교하지 말 것.
- **`nextActions`의 `kind:"deck"`이 빈칸에 넣기도 권함.** 이때 `replaced`가 없음(지금 화면은 덱 창을 엶. `setDeck(지금 덱 + id)`로 바로 넣어도 됨).
- **추천 순서가 지갑을 봄**: 지갑의 25%보다 싼 것은 모두 같은 값으로 침. 25 P짜리 강화가 두 배로 세지는 앱보다 먼저 나오던 문제.
- 화면에서 고칠 것: 덱 창의 **자동** 버튼은 언제나 칸을 다 채움. 앱을 빼서 세지면 빼야 ▲▼와 맞음(`tools/game-page/game.tpl.html`의 `data-dkauto`).
- **순위 서버는 같은 코어로 다시 만들어야 함**(Lv 10 전 첫 회차의 수입 배율이 2.5배 → 1.6배로 바뀌어 점수가 달라짐).

## 성장판 하나로 · 덱만 강화 · 산 앱은 보관함 먼저 (12/23, 사용자 승인)

- **규칙은 성장판 하나.** `WebSession()`의 기본값과 개발 서버의 기본값이 `RuleSet.growthV1()`. 폰 앱(`GameBridge.kt`)은 세션을 만들 때 규칙을 따로 넘기지 않으므로 새로 시작·불러오기·데이터 초기화가 모두 성장판으로 켜짐. 옛 규칙은 연구용으로만 `serve … --old-rules`. 예전 저장 호환은 따로 챙기지 않음(공개한 적 없음).
- **`upgradeN?n=all`은 덱에 든 앱만 올림.** 보관함 앱은 하나씩 올림.
- **`buy`는 덱이 최소 장수보다 적을 때만 자동으로 넣음.** 그 밖에는 보관함으로 감. `equip=1`은 덱이 세질 때만 넣음(빈칸이든 교체든 가장 센 자리). 약해지면 넣지 않음.
- **`deckOffer {apps[], replaces, permille, power, powerShort}`**: 보관함 앱을 덱에 넣는 가장 센 방법. `permille`은 덱 세기 변화(▲ 양수, ▼ 음수). `apps`를 그대로 `setDeck`에 넘기면 됨. 켜진 세트와 변이는 깨지 않음. `buy` 응답(덱에 안 들어갔을 때)과 `panel.apps[]`(보관함 앱, 살 수 있는 앱은 산 뒤를 가정)에 옴.
- 최소 장수가 늘 때 자동으로 채우는 앱은 티어가 아니라 지금 가장 잘 버는 앱.
- **`buyBackup?item=all`**(12/24): 살 수 있는 백업 강화를 싼 것부터 더 못 살 때까지 삼. 하나씩 누르던 화면의 "모두 사기"용이고, 한 단계씩 사는 것과 결과·가격이 같음.

## 주간전 · 숙련도 (12/22, 화면 세션 담당)

### 1. 주간전 규칙
- **순위는 키운 만큼(12/22 사용자 결정).** 주간전과 일일 도전 순위전 모두 내 덱·앱 레벨·별·세트·덱 연구·보조·백업·클라우드 강화 그대로 싸움. 예전의 "모두 같은 고정 덱" 규칙은 없어짐.
- 점수 = **성장 점수 + 이번 판 점수**. 성장 점수는 덱의 모든 앱을 한 번씩 치울 때 버는 P를 로그로 바꾼 값(10배 = +1000점, 상한 1,000,000)이고 판은 이 점수에서 시작함. 끝없이 커져도 읽을 수 있고, 10배 차이는 실력으로 못 뒤집지만 비슷한 사람끼리는 실력으로 갈림(한 판 약 300~900점).
- 가져가지 않는 것: 수입 부스트·패스·체험 변이처럼 기한이 있는 것, P·데이터·계정 정보, 방문·탭으로 버는 카드(알림훈련·생일 축하). 판 안에서는 레벨이 오르지 않음.
- **겨루는 덱은 지금까지 가장 강했던 내 덱.** 공장 초기화·동기화·덱 교체로 지금 덱이 약해지면 그 직전 성장을 `Account.rankBuild`에 남기고, 지금 것과 비교해 강한 쪽으로 겨룸. 초기화를 해도 순위에서 손해가 없음(8주 시뮬레이션: 기억하지 않으면 21,710 → 8,616으로 떨어짐).
- **리그**(`RankLeague`): 성장 점수로 나눔. 브론즈 0, 실버 4,000, 골드 7,000, 플래티넘 12,000, 다이아 16,000, 마스터 19,000, 레전드 22,000, 그 뒤로 3,000점마다 레전드 2, 3, …. 무과금 중앙값 기준 실버 3~7일, 골드 2주, 플래티넘 3주, 다이아 4주, 마스터 6주쯤. 한 주의 리그는 그 주 첫 순위 판에서 정해지고 월요일까지 유지됨. 주중에 더 크면 그 리그에서 유리하고, 다음 주에 올라감. 근거 재현과 새 기준 제안: `tools/economy-sim/league-power.sh <폴더>`(성장판, 5유형 × 시드 4 × 84일, 중간에 끊겨도 이어서 돎).
- **얼굴**: 재생 결과와 공개 점수에 `face`("phone:3,flash:1", 덱에서 ★ 높은 순 앱 셋). 서버가 검증된 성장본에서 만들고 형식이 틀리면 빈 값. `meta.contest.face`는 내 것.
- **주간 보상은 하나**: 일일 도전 순위와 주간전 순위 중 높은 쪽의 조각을 받음(1위 8, 상위 10 5, 상위 100 3, 참가 1. 금액 그대로, 주당 한 번 그대로). 사람이 적은 리그의 과지급을 막으려고 1위는 10명 이상, 상위 10은 상위 10% 안, 상위 100은 절반 안일 때만.
- 한 주(UTC 월요일 0시 시작) 30번 밀기, 한 판 5분. 줄 배치와 난수 씨앗은 그 주 모두 같고 앱만 내 덱.
- 주제 3개가 매주 돌아감. 기본은 터짐 1번 10점.
  - `plan` 두 수 성공 +50, 예고 적중 +5
  - `spam` 스팸을 밀어 낸 터짐은 3배. 이 주에만 스팸이 4번마다 나오고(보통 11번) 두 줄이 깔린 채 시작. 중앙값: 무작위 100, 눈앞만 봄 440, 한 수 앞까지 봄 860점
  - `fever` 피버 중 터짐은 2배(피버 게이지가 가득 찬 채 시작). 피버 버튼은 이 주에만 보임
- 순위 도전은 하루 3번, 그 주 최고 점수만 올라감. 연습은 제한 없음. 열쇠·배터리·P를 쓰지도 주지도 않음.
- **규칙은 성장판 하나(12/23).** 순위전은 폰과 서버 모두 `RankedBuild.engine()` = `growthV1()`로만 돎. 기록에 규칙을 고르는 칸(`edition`)이 없고, 넣어 보내면 서버가 거절함.
- **밀기 기록판(12/23).** 주간전 한 번에서 **밀어서 번 점수**(`gained`, 성장 점수를 뺀 것)만 겨루는 둘째 순위. 리그 없이 모두 한 줄, 보상 없음, 주마다 새로 시작. 본 순위·리그·왕관·보상은 그대로. 그 주 가장 높은 `gained`를 남기므로 본 순위의 최고 점수와 다른 회차일 수 있음. 한 번도 못 터뜨린 회차(0점)는 올라가지 않음.

### 2. 코어 응답
- `contestStart` → `{ok, info, state}`, 거절 이유 `active`(이미 도는 판), `week_close`(주가 5분 안에 바뀜).
- 도는 동안 `swipe`·`fever`·`snapshot`·`hint`는 주간전 판에 적용. 밀기 응답에 `contestPoints`, 상태에 `contest {theme, points, power, swipesLeft, remainingMs}`(`points`는 성장 점수를 포함)와 예고 정보(`nextRefill`, `forecastPlan`, `combo` 등).
- `contestEnd` → `{ok, week, theme, points, power, swipes, gained, gainedBest, gainedNew, parts, moves, build, titleId, state}`. 본 게임은 시작 전 그대로 돌아옴. `titleId`는 12/23에 추가(그전에는 주간전 순위에 칭호가 비어 올라갔음).
- `contestEnd.gained`는 이번 회차에 밀어서 번 점수(= `points - power`), `gainedBest`는 이번 주 내 최고, `gainedNew`는 이번에 새로 세웠는지. **서버가 연 회차만 최고로 셈.** 연습은 `gained`만 오고 기록은 그대로. 폰에서는 앱이 판단하고(`rankBegin`으로 연 회차), 개발 서버에서는 화면이 `contestEnd?counted=1`로 부름(없으면 연습).
- `contestEnd.parts[] {id, count, points}`(12/22): 이번 회차 점수를 어디서 벌었는지. `burst`(터진 횟수)와 그 주 주제의 `plan`·`forecast`·`spam`·`fever`. 합은 `points - power`. 점수 계산은 그대로.
- `meta.contest {week, theme, nextTheme, swipes, endsAt, runMs, deck, power}`. `deck`은 내 덱 `{id, name, level, stars}`, `power`는 겨룰 덱의 성장 점수. `kept`(기억한 덱을 쓰는 중), `league`, `leagueFrom`, `leagueNext`(다음 리그가 열리는 점수)도 옴. `gainedBest`는 이번 주 기록판의 내 최고(0 = 아직 없음, 폰에 저장된 값이라 목록이 오면 `mine.score`가 먼저). `meta`의 `deck`·`power`도 같음(일일 도전).
- 일일 도전 `challengeStartV2`: 본편 규칙과 예고·콤보를 그대로 쓰고 피버만 없음. `challengeV2 {rule, swipesLeft, weeklyPoints, power}`, `challengeEnd`에 `power`, `build`. 점수 = 1000·log10(덱의 힘 + 규칙으로 번 양). 횟수를 세는 요일은 횟수 × 덱의 힘(긴 연쇄 ×10, 서로 다른 앱 ×3)으로 바꿔 더함.
- `build`는 성장만 담은 저장 문자열(보통 0.3~3KB, 상한 48,000자). 코드는 `Ranked.kt`. **게임에서 가질 수 없는 성장은 재생을 거절함**: 그 레벨의 덱 장수(`canSetDeck`), 카드 칸 수, 보조·백업 강화 상한.

### 3. 서버
- `beginContest` → `runId`, `submitContest(runId, points, titleId, moves, build)`(일일 `submitWeeklyL1`도 같은 모양, 다른 칸이 하나라도 있으면 `invalid_payload`) → 서버가 다시 돌려 점수를 계산해 `YYYY-Www-C1` 판에 저장. 검증 서버 경로는 `/contest/verify`.
- 재생 결과 `{points, cap, swipeLimit, league, face, gained}`. `gained`는 재생에서만 나오고 폰은 보내지 않음. 응답 `{accepted, points, best, league, gained, gainedBest}`.
- 기록판 저장: 같은 공개 문서 `weekly/{YYYY-Www-C1}/scores/{가명}`에 `gained`, `gainedFace`(그 회차의 덱 얼굴), `gainedKey`(점수 7자리 + 먼저 한 사람이 앞 + 가명). `gainedKey` 내림차순 한 번이면 순서대로 나옴. 필드 하나짜리 정렬이라 색인을 따로 만들지 않고, 보안 규칙도 기존 `scores` 읽기 공개·쓰기 금지 그대로. 계정 삭제 때 함께 지워짐.
- **폰 호출 `Game.rankGained(id, board, before)`** → `window.onRank(id, ok, reason, info)`. `board`는 이번 주 `YYYY-Www-C1`, `before`는 지난주. 게스트도 볼 수 있음(`signedIn:false`, `mine` 없음). 한 번 여는 데 문서 최대 54개와 집계 2번을 읽으므로 탭을 오갈 때마다 다시 부르지 말 것.

```json
{"signedIn":true,"top":[{"name":"#a1b2c3","score":"640","me":false,"titleId":"","face":"phone:3,flash:1,memo:0"}],"of":184,"mine":{"name":"#d4e5f6","score":"410","me":true,"titleId":"","face":"memo:0,alarm:0,weather:0","rank":63},"last":[{"name":"#0f1e2d","score":"702","me":false,"titleId":"","face":"kakao:5,mail:4,tube:4"}]}
```

`top` 최대 50줄, `of`는 기록판에 오른 사람 수, `mine`은 50위 밖이어도 옴(기록이 없으면 없음), `last`는 지난주 1~3위(없으면 빈 배열). `score`는 문자열.
- `settleWeekly`가 일일 리그와 주간전을 함께 정산. **배포 전에는 순위가 비어 있고 연습만 됨.**
- 같이 고침: 앱이 일일 도전 순위를 예전 형식으로 보내 새 서버가 받지 않던 문제. 이제 시작할 때 `beginWeeklyL1`, 끝날 때 밀기 기록을 보냄.

- 오늘의 미션 `missions[]`에 `id`(Bursts·Swipes·Chain·Spam·Upgrades·Waves) 추가. 화면이 종류별 그림을 붙이는 데만 씀.

### 4. 숙련도
- 본 게임 밀기만 셈(도전·주간전 제외). `meta.mastery[] {id, now, tier, tiers, goal, from}`, 밀기 응답에 새로 딴 메달 `masteryUp[] {id, tier}`.
- 밀기 응답 `masteryNear[] {id, tier, left}`(12/22): 다음 메달까지 마지막 10분의 1(최대 10번)에 들어선 밀기에 한 번만.
- 메달 4개 뒤로 끝이 없음(12/22): `tier`가 `tiers`(4)를 넘으면 넘은 만큼이 별 수. 별 하나 = 마지막 메달만큼 한 번 더(콤보만 5연속 더). `goal`·`from`은 언제나 다음 메달·별 기준. `meta.masteryLevel` = 여섯 종류 tier의 합. 보상은 그대로 칭호뿐.
- 두 수 작전 1/10/40/120, 큰 그림 1/5/20/60, 예고 적중 10/100/500/2000, 끊기지 않는 손(최고 콤보) 5/12/20/30, 순서 맞추기 1/5/20/60, 스팸 역이용 5/50/200/800.
- 보상은 메달과 칭호뿐(세 번째 메달). 재화를 주지 않아 성장 속도에 영향 없음. 저장 위치는 `Account.skill`.

## 고성급 덱 표시 · 화면 853fa74c

### 1. 변이 분류와 덱 별

본편 snapshot 발췌. 권리가 배정된 앱의 추가 분류를 코어 카탈로그에서 읽는다. 미배정 또는 분류를 모르면 category를 생략한다. 배정을 유지하고 덱에서 뺀 경우에도 category가 있을 수 있다. 판에서는 mutationLinks 배열이 존재하고 active가 true일 때만 해당 앱에 배지를 단다. 권리와 별개로 체험 중에는 mutationTrial.status가 active일 때 mutationTrial.app 및 mutationTrial.category를 쓴다. 체험 후보는 기존 offers[].category를 유지한다. 현재 분류는 Media와 Daily다.

```json
{"prestigeExchange":{"mutation":{"app":"game_blocks","grade":1,"active":true,"category":"Media"}},"deckApps":[{"id":"game_blocks","stars":5},{"id":"ott","stars":0}]}
```

deckApps[].stars는 장착 앱의 현재 별 개수(0~5)다. 판의 앱 ID로 조회하고 덱에 없는 앱에 별을 추정하지 않는다. 일일 도전에서는 0이다.

### 2. 다음 단계까지 필요한 별

```json
{"setProgress":[{"setId":"cascade","tier":2,"owned":1,"need":3,"missingAppIds":["mail","tube"],"missing":[{"app":"mail","stars":3,"needStars":4,"equipped":true},{"app":"tube","stars":5,"needStars":4,"equipped":false}]}]}
```

tier는 기존 목표 단계다. missing은 missingAppIds와 같은 순서며 완성 시 빈 배열이다. needStars는 목표 별 개수다. 추가 필요량은 max(0, needStars − stars)다. 예시에서 mail은 ★1 부족하고 tube는 별이 충분해 덱 편성만 필요하다. 미장착은 앱 미보유도 포함하므로 구매 여부는 기존 보유 목록으로 구분한다. 1단계는 첫 두 앱 ★3·3, 2단계는 세 앱 ★5·4·4다.

### 3. 밀기 한 번의 실제 세트 발동

```json
{"setFired":[{"setId":"cascade","tier":2},{"setId":"relay","tier":2}]}
```

세트 지원 본편에서 성공한 밀기 응답 최상위 배열이다. 밀기 직전 활성 단계로 세트당 한 번만 실린다. 준비 상태, 일반 앱, 조합 단독 효과는 제외한다. 발동 없으면 빈 배열, 도전과 미지원 규칙에서는 생략한다. 세트 가산은 상한 적용 등으로 지갑에 그대로 들어오지 않을 수 있다. 기존 effectSources의 같은 id에서 게이지·환급·추가 보충·정산 전 가산 등 상세를 읽고 같은 효과를 중복 표시하지 않는다. 저장·가격·정산 변경 없음.

## 연쇄 편집과 연속 폭발 연동 실험

### 1. 조건과 신호

개발 서버의 `--skill-play` 및 `--mutation-links`에서 두 세트가 동시에 유효하면 본편 snapshot의 기존 `setPlay`에 아래 값이 추가된다. 기본판·도전·미완성 조합은 새 필드를 생략한다.

```json
{"setPlay":{"relayPair":true,"cascadeReady":true}}
```

relayPair는 조합 보유 여부다. cascadeReady는 직전 밀기에서 실제로 세 번 이상 폭발해 다음 밀기에 기회가 생겼다는 뜻이다. 둘 다 참일 때 첫 폭발 앱이 미래시 첫 칸과 같으면 기본 두 줄에 같은 앱 한 쌍을 더 예약한다. 교환·기존 패턴 차례·메모 10단계 자체 추가 보충과 중첩하지 않는다. 준비 상태는 기존 규칙대로 새로 판정한다.

### 2. 지급과 재현

```json
{"forecastHit":true,"effectSources":[{"id":"relay","kind":"set","extraDrops":2,"extraGoalSteps":2}]}
```

밀기 응답 발췌. extraDrops는 판에 실제로 생성된 추가 줄 수(1 또는 2)이며 0이면 생략한다. 작업 상한이나 연쇄 종료로 남은 예약은 버린다. 추가 줄은 기존 spawn 비트에 이미 들어 있다. 별도 P 지급이나 목표 진도와 합산하지 않는다. 추가 폭발을 보장하지 않는다.

개발 서버에서 `growthFixture?kind=relayPair` 직후 `swipe?id=4`를 호출한다. 첫 적중과 extraDrops 2를 확인한다. 권한이나 새로운 저장 필드는 필요 없다. 인증번호·행운 알림의 보전분 복사 제외는 시뮬레이터에서만 시험한다.

## 변이 연결 실험

### 1. 표시 조건과 응답

개발 서버에 `--mutation-links`를 주면 성장·기술 규칙과 함께 켜진다. 기존 `--skill-play` 단독, 기본판, 일일 도전에는 필드가 없다. 본편 snapshot의 mutationLinks는 현재 줄 배열에서 읽은 후보 목록이다. 빈 배열은 연결 가능한 줄이 없다는 뜻이다. 배터리 등 밀기 가능 여부는 기존 값을 따른다.

```json
{"mutationLinks":[{"app":"game_blocks","partner":"ott","rowId":3,"matchIds":[2,4]}]}
```

rowId는 직접 밀 가운데 줄 ID, matchIds는 위·아래 순서다. app은 변이 보유 앱, partner는 현재 덱에서 변이 카테고리에 속하는 짝이다. 위아래 배치에 따라 app이 아래일 수도 있다. 성공한 밀기에서만 응답 최상위에 단수형으로 온다.

```json
{"mutationLink":{"app":"game_blocks","partner":"ott","rowId":3,"matchIds":[2,4]}}
```

점수는 기존 merged와 burst를 그대로 따른다. 위쪽 앱이 합체 결과로 남고 그 앱 기준으로 미래시를 판정한다. 이 필드에 별도 수입을 더하지 않는다. 연결 가능 표시는 기회 안내다. 판이 바뀌면 직전 배열을 버리고, 다른 앱끼리 이미 맞닿은 줄은 직접 발동시키지 않는다. 새 연결과 두 수 성공 표식을 혼용하지 않는다.

### 2. 검수와 호환

- 개발 서버의 `growthFixture?kind=linkMedia`는 노블록스와 미디어, `linkDaily`는 포크몬 고와 생활 앱이다. 각각 3번을 밀어 4→2 합체와 2번 폭발을 본다. 체험 마지막 수에도 해당 밀기는 유효하고 다음 판에서는 사라진다.
- 계정 보유권과 기존 체험 조건은 유지한다. 스팸 돌진이 이미 합체를 허용하는 경우와 지도 고유 접촉은 변이 실적으로 중복 기록하지 않는다. 덱 교체·체험 종료·시트 전환 때 표시를 재사용하지 않는다.
- 성장판 deckPreview의 starPlans[].opportunities는 최근 30회 내 조건 충족 기회다. 방어는 배터리가 필요한 스팸·전화 제거만, 점화는 게이지를 올릴 수 있는 물리 두 폭발 이상만 센다. 초반 안내는 점화만 가능하며 일반 버그 타임 무료 밀기는 두 항목에서 제외한다. 게이지 포화나 실제 환급을 반영한 영수증은 기존 effectSources를 쓴다.

## 기술 판정과 피버 입력 시간 실험

### 1. 시작 조건과 판정

개발 서버에 `--skill-play`를 지정하면 성장판에서만 켜진다. 기본 빌드, 기존 `--growth-v1`, 일일 도전·순위 재생은 그대로다. 미리 보기 예시로 `/api/growthFixture?kind=plan`에서 2번을 밀고 3번을 민다. 실제 시험 전에 테스트 전용 서버인지 확인한다.

일반 밀기 응답의 judge와 state.judge에 같은 객체가 온다. 다음 snapshot에 재생하지 않는다. 기존 grade는 하위 호환용 수입 평가다. skillGrade가 있으면 이것 하나만 판정으로 사용한다. 아래는 plan 예제의 두 번째 응답에서 추린 값이다.

```json
{"judge":{"grade":"perfect","skillGrade":"amazing","combo":1,"comboAction":"advance","comboBonusPermille":0,"techniqueBonusPermille":150,"techniques":["double","layer","forecast"],"feverAddedMs":0},"planBonusPermille":750}
```

- comboAction은 advance(합체·폭발 시 한 단계), hold(기록 유지), halve(정수 절반), break(0)다. 무효 입력·도전은 판정하지 않는다. 무의미한 일반 밀기만 miss다. 첫 회차 무료 밀기 구간, 합칠 수 있는 줄이 없는 판, 준비 수, 방해 제거와 이벤트 사용은 폭발하지 않아도 보호한다. hold와 miss에 콤보 수입 가산은 없다. 기존 지갑이나 피버 게이지를 회수하지 않는다.
- skillGrade는 miss / hold / good / great / perfect / amazing / legendary 중 하나다. amazing은 두 수 완성, legendary는 두 수 완성·겹연쇄·미래시 동시 적중이다. 자연히 발생한 겹연쇄만으로 최상위 판정을 주지 않는다. 준비 수의 setup은 시도 표시다. 첫 수 뒤 판이 바뀌면 다음 수 보너스를 보장하지 않는다.
- techniques는 setup(준비), double(두 수 완성), nested(첫 수 전부터 보인 안팎 두 쌍이 두 번째 수에서 같은 ID로 순서대로 폭발), layer(한 수로 터지거나 첫 수 뒤 보충으로 완성된 겹폭발), forecast(미래시), counter(스팸을 밀고 폭발), cascade(물리 폭발 9회 이상) 조합이다. 태그마다 알림을 쌓지 않는다. 기존 두 수 성공 팝 및 마름모는 planBonusPermille > 0 조건을 유지한다. double만 보고 다시 울리지 않는다.
- comboBonusPermille과 techniqueBonusPermille은 합한 뒤 한 번 곱하는 천분율이다. 기존 planBonusPermille과는 별도 단계다. 실제 수령 P는 코어 정산을 그대로 사용한다. 콤보가 유지되어도 해당 수에 가산이 없으면 0이다.

### 2. 피버 재생 시간 계약

```json
{"feverPlaybackToken":"example-token","state":{"fever":{"activeMs":8700,"durationMs":10000,"extendedMs":700,"extensionCapMs":5000,"playbackUsedMs":1000,"playbackCapMs":4000}}}
```

- 기존 swipe 호출은 시간이 계속 흐른다. 연출이 입력을 막는 호스트만 `WebSession.swipe(rowId, now, true)`를 호출한다. 개발 서버는 `/api/swipe?id=3&playback=1`이다. 성공한 본편 피버 밀기에서만 최상위 feverPlaybackToken이 온다. 연출로 막지 않는 입력에는 요청하지 않는다.
- 입력이 다시 가능해지는 순간에만 `WebSession.feverInputReady(token, now)`를 1회 호출한다. 개발 서버는 `/api/feverInputReady?token=...`이다. now는 호스트 시각(ms)이다. 호출자는 경과 시간을 지정하지 않는다. 응답 예시는 `{"ok":true,"pausedMs":2100,"activeMs":8700}`이다. 전송 실패 시 밀기를 재전송하지 않는다.
- 토큰은 세션 안에서만 유효하고, 같은 토큰을 다시 쓰거나 오래된 토큰을 보내면 ok=false다. 입력 잠금은 밀기당 최대 6초다. 피버 한 번에 실제로 돌려주는 시간은 모든 밀기 합계 최대 4초다. 예를 들어 첫 연출에 3초를 썼다면 두 번째 연출이 2초여도 pausedMs는 1000이다. 한도를 다 써도 토큰이 있으면 입력 재개를 알려야 한다. 그 사이 추가 밀기는 ok=false, reason=playback이다. 시트 열기·백그라운드 전환 때는 즉시 입력 잠금을 끝내고 offline 동안에는 보호하지 않는다. 앱 재시작 시 미결 토큰은 복구하지 않는다.
- snapshot.fever.activeMs가 실제 남은 시간이다. durationMs는 시작 시 기본 지속 시간, extendedMs는 기술로 얻은 누적 연장, extensionCapMs는 그 상한이다. 연출 시간 제외분은 기술 연장과 별개다. playbackUsedMs는 이번 피버에서 이미 보전한 누적 시간, playbackCapMs는 총 한도다. 두 값 모두 밀리초다. 보전 누적값은 저장·복원하며 다음 피버 시작 시 0으로 초기화한다. 이전 저장에 누적값이 없으면 0이다. judge.feverAddedMs에는 이번 수에서 상한 적용 후 실제 늘어난 ms만 담는다.

### 3. 일반 힌트와 준비한 수의 마무리

기존 `hint()`의 id는 유지한다. 기본판, 첫 밀기와 일일 도전에는 기존처럼 id만 보낸다. 기술 실험판에서 본편 한 번 밀기 이후에만 다음 정보를 더한다. 예시는 plan에서 2번을 밀고 3번을 밀기 전이다.

```json
{"id":3,"kind":"finish","atSwipe":9,"matchIds":[1,4]}
```

- id는 밀 줄 ID다. atSwipe는 이번 판의 누적 밀기 횟수다. 화면은 요청 당시 판과 같은지 확인하고, 입력·덱 변경·시트 전환·회차 전환에 오래된 응답을 버린다.
- finish는 아직 유효한 미래시 두 수 또는 직전 수로 준비한 쌍이다. burst는 보이는 판에서 즉시 폭발을 기대하는 줄이다. prepare는 즉시 합칠 줄이 없을 때 다음 연결을 만드는 첫 수다. matchIds는 위·아래 짝 두 줄 ID다. clear는 일반 정리이며 폭발 약속이 없다. wait는 밀기 불가로 id=null이다. clear와 wait의 matchIds는 빈 배열이다.
- 힌트를 봤다는 정보는 저장하거나 정산에 쓰지 않는다. 현재 화면의 일반 대기 힌트는 autoOn 경로에서 중지돼 있다. 연결 여부와 시점은 [화면 요청](../status/lead-queue.md) 참고. 이번 실험은 호출 시 선택하는 줄만 바꾼다.

## 12/20 후속 · 두 수 설계와 성장판 세트

### 1. 미래시를 두 수 앞에서 쓰기

기본판과 성장판의 snapshot 및 밀기 후 state에 다음 둘 중 하나가 올 수 있다. 일일 도전, 기회가 없는 판에서는 생략한다. 응답을 받을 때마다 교체하며, 생략되면 지운다.

```json
{"forecastPlan":{"phase":"possible","sourceSlot":2,"app":"alarm","atSwipe":8,"matchIds":[1,4],"bonusPermille":750}}
```
```json
{"forecastPlan":{"phase":"ready","sourceSlot":2,"app":"alarm","atSwipe":9,"matchIds":[1,4],"bonusPermille":750}}
```

- possible은 이미 바로 합칠 수 있는 다른 수가 있는 판에서, 미래시 sourceSlot 칸과 같은 앱 두 줄 사이에 두 줄이 낀 경우다. 바깥 두 줄 ID만 위에서 아래 순서로 준다. 해당 칸에 작은 연결 표시만 권한다. 안쪽 두 줄 중 즉시 합체가 없는 줄을 밀어 두 줄을 보존해야 한다. 어느 쪽이든 된다고 안내하지 않는다. 여러 쌍이면 가장 가까운 예고를 우선하고 같은 칸이면 가장 아래 한 쌍을 표시하며 다른 유효한 쌍도 인정한다.
- ready는 두 줄 사이 한 줄만 남은 상태다. 미래시 첫 칸과 바깥 두 줄만 연결한다. 같은 판의 바로 다음 밀기에서 가운데 줄을 밀어 예고가 적중하면 밀기 응답 최상위에 `{"forecastHit":true,"planBonusPermille":750}`이 온다. 이때만 ‘두 수 성공 +75%’ / ‘Two-move match +75%’를 한 번 표시한다. 준비 자체엔 추가 지급이 없고 콤보도 보호하지 않는다.
- 750‰는 마무리 수의 대상 수입 가산이다. 노트·Board·버그 타임과 합산 후 콤보 및 지급 상한을 적용한다. 스팸 자체 정리비는 제외한다. 예고 적중만으로 성공을 추정하거나 지갑에 금액을 더하지 않는다.
- 6수 이전, 예약 패턴, 버그 타임 진행 중·시작 직전, 피버 밖에서 두 번 밀기 어려운 경우에는 새 제안을 하지 않는다. 다른 밀기·교환·장착 앱 변경 시 준비가 풀린다. 저장 후에도 줄 ID, 양쪽 앱, 간격, 밀기 횟수와 예고가 맞아야 한다. 기존 저장의 준비 상태 기본값은 없음이다.
- 개발 서버 `--growth-v1`에서 `/api/growthFixture?kind=plan`을 매번 새로 읽는다. 2→3과 3→2 모두 성공, 2→6은 취소, 첫 수 4는 즉시 폭발 대조다. 안내는 방전 목표·판 읽기·쿠키크러쉬와 겹치면 양보한다.

### 1-1. 큰 덱의 두 수 복사 · sourceSlot

`forecastPlan.sourceSlot`은 준비하기 **전** 예고의 위치다. 첫 칸=1, 가능한 값 2~5, 옛 응답은 2로 읽는다. 기존 `patternNote.startsAtSlot`의 0 기준은 바뀌지 않는다. possible일 때만 `nextRefill[sourceSlot-1]`을 표시한다. ready가 되면 원래 번호를 유지하되 강조는 항상 **첫 칸**이다. 미리보기 자체는 서버가 보내는 nextRefill 순서로 교체한다.

|장착 앱|연쇄 편집|쓸 수 있는 칸|
|---|---|---|
|5개 이하|무관|2|
|6개 이상|없음|2~3|
|6개 이상|1단계|2~4|
|6개 이상|2단계|2~5|

세트 단계는 장착 순서와 무관하다. game_match·edit 각각 ★3 이상이 1단계, game_match ★5·edit ★4·game_dash ★4 이상이면 2단계다. 기존 목표 추가 진행 효과도 유지한다. 예고 노트 첫 음을 바로 앞두면 둘째 칸만 쓴다. 준비하면 해당 앱을 다음 수 첫 칸에 한 번 복사한다. 뒤쪽 원본은 그대로 남으며, 첫 칸을 맞히지 않으면 보너스가 없다. 지급률·에너지·피버 시간은 유지한다.

개발 서버 `--growth-v1`의 `/api/growthFixture?kind=planRelay`에서 아래 순서를 확인한다. 2번 줄을 밀면 첫 칸이 alarm 대신 game_match가 된다. 3번 줄을 밀면 planBonusPermille=750이고 첫 칸은 weather로 돌아온다. 반대 순서도 가능하다.

```json
{"nextRefill":["game_dash","alarm","weather","memo","game_match"],"forecastPlan":{"phase":"possible","sourceSlot":5,"app":"game_match","atSwipe":17,"matchIds":[1,4],"bonusPermille":750}}
```
```json
{"nextRefill":["game_match","weather","memo","game_match","edit"],"forecastPlan":{"phase":"ready","sourceSlot":5,"app":"game_match","atSwipe":18,"matchIds":[1,4],"bonusPermille":750}}
```

### 1-2. 버그 타임 예고와 두 수 준비가 겹칠 때

`specialStage.startsInSwipes`는 버그 타임 직전까지 남은 일반 밀기 횟수다. 슬롯을 세지 않는다. 예를 들어 값이 2이면 둘째와 셋째 아이콘 **사이**에 시작 표시를 둔다. 시작 전 2~4수에는 `forecastPlan.phase=possible`이 함께 올 수 있다. 1수 전에는 새 준비를 열지 않지만 직전 준비를 마칠 수 있다.

개발 서버 `--growth-v1`의 `/api/growthFixture?kind=planStage`에서 아래 응답 부분을 확인한다. 2번 줄, 이어서 3번 줄을 밀면 마지막 응답에 성공과 시작이 함께 온다. 다음 예시는 필요한 필드만 추렸다.

```json
[
  {"forecastPlan":{"phase":"possible","sourceSlot":5},"specialStage":{"startsInSwipes":2,"activeMs":0}},
  {"state":{"forecastPlan":{"phase":"ready","sourceSlot":5},"specialStage":{"startsInSwipes":1,"activeMs":0}}},
  {"planBonusPermille":750,"state":{"specialStage":{"startsInSwipes":0,"activeMs":30000,"bonusLeft":5}}}
]
```

마지막 수 자체는 일반 밀기다. 버그 타임 추가 보상은 아직 없고 다음 밀기부터 자격이 생긴다. 레벨업 전용 카드와 겹치면 성공 표시만 미룬다. 재정산·밀기 재전송은 하지 않는다.

### 2. 성장판 setPlay 표시

성장판 본편 snapshot().setPlay에만 있다. 아래는 한 세트 예시다. 미제공·도전·해당 능력 0이면 숨긴다. 설명 원문은 [star-play.v1.json](../content/star-play.v1.json)에서 같은 ID를 찾는다. 효과 설명은 덱에서, 현재 상태는 관련 조작 위치에서만 보여 준다.

```json
{"setPlay":{"guardRecovery":5,"guardWait":2,"feverExtraMs":0,"forecastSteps":0,"followPermille":0,"cascadeReady":false}}
```

|세트|조작 전 표시|실제 발동 근거|
|---|---|---|
|firewall|guardRecovery 5/3회. guardWait가 0이면 스팸 옆 ‘환급 준비’, 양수면 스팸 외 배터리 사용 잔여 횟수. 해제 중 남은 대기는 숨김|배터리로 스팸을 밀어 실제 폭발, 다른 충전이 없을 때 effectSources의 id=firewall, refundedCells=1만 배터리 옆에 표시|
|ignition|피버 버튼에 feverExtraMs 3000/6000을 초로 변환해 +3/+6초|fever 성공의 ignitionExtraMs로 확인. 표시된 지속 시간에 다시 더하지 않음|
|relay|목표 링에 forecastSteps 1/2. 배터리를 쓰고 예고 적중, 실제 폭발 2회 이상, 목표 조건 충족 시 추가 진행|id=relay의 extraGoalSteps만 표시. 남은 목표량에 따라 작아지거나 생략됨|
|cascade|followPermille 150/300, cascadeReady가 참일 때만 ‘다음 3번째 폭발 +15%/+30%’. 직전 실제 3폭발 이상 후 다음 밀기 한정|id=cascade의 followBeforeScaleP 및 followBeforeScalePShort는 addedBeforeScaleP에 포함된 배율 적용 전 몫. 지갑 증가분으로 표시 금지|

`/api/growthFixture?kind=guardPlay`, `relayPlay`, `cascadePlay`는 각각 줄 4를 밀고, `ignitionPlay`는 피버를 켠다. 화면은 별도 구매·수령 호출 없이 기존 응답만 읽는다.

## 12/20 리듬 리뉴얼 · lead-queue 25~30

기준 ccr-miru-live-pilot f7d1fd36(5d30b3ee 포함) 이후. 기본 play 및 성장판 공통. 아래 항목은 일일 도전과 순위 계산에 사용하지 않는다. 12/18 설명에서 **판 크기·예고 길이·Board 효과**를 아래로 대체한다.

### 1. 판과 미래시 (25·26·30)

기본 9줄, 앱 6개 이상이면 10줄. 저장 공간 부족은 기존처럼 한 줄 감소. 10줄 초과 저장은 아래 10줄을 남기고 추가 지급 없이 연다. 덱을 줄일 때는 기존 판이 자연스럽게 줄도록 보충만 줄인다. 보조와 백업의 Board는 각각 첫 폭발 예고 적중 수입 +5%, 합산 +10%로 바뀐다. 이름과 조건은 [한·영 설명](../content/star-labels.v1.json)의 byId 안 assist.Board, backup.Board를 우선한다. panel의 assists·backupShop 해당 항목에 forecastBonusPermille=50, snapshot에는 소유한 합계다. 이전의 ‘줄 +1’ 설명을 표시하지 않는다.

```json
{"nextRefill":["alarm","memo","alarm","memo","alarm"],"refillMatchCount":10,"forecastBonusPermille":50,"combo":3,"patternNote":{"id":1,"apps":["memo","alarm"],"startsAtSlot":1,"progress":0,"reward":{"bonusPermille":150}}}
```

예고는 현재부터 앞으로 다섯 번 밀기의 첫 물리 폭발 보충 앱이다. 패턴 카드 예약 시 nextRefill·patternNote를 함께 생략한다. 과열 때 화면에서 일부만 보여도 배열을 자르지 않는다. 미래시 칸 해금은 보류한다.

### 2. 밀기 판정과 노트 (27·28)

```json
{"judge":{"grade":"perfect","combo":4,"comboBonusPermille":15},"state":{"combo":4,"judge":{"grade":"perfect","combo":4,"comboBonusPermille":15}},"patternCompleted":true}
```

예고가 있던 본편 밀기에는 최상위 forecastHit(boolean)가 적중 여부다. 보충 개수로 추측하지 않는다. 성공한 본편 밀기 응답의 최상위와 그 응답 state에 같은 judge를 준다. 화면은 state만 한 번 읽는다. 평소 snapshot에는 combo만 있고 grade를 재생하지 않는다. 거절·교환·도전에는 judge가 없다. 같은 상태·시각·난수로 각 줄의 직접 지급 예상액을 비교한다. 판 보너스와 스팸 직접 지급, 한도는 반영하고 성장 보정·준비금·콤보 자체는 뺀다. 90% 이상 perfect, 60% 이상 great, 나머지와 0점은 good. 앞의 두 등급은 연속 수를 올린다. good과 교환은 끊는다. 두 번째부터 +5‰씩 최대 +30‰. 박자·속도 판정은 없다.

노트는 회차 13·14번째 밀기부터 16수 간격으로 두 번 연속 예고를 맞히는 목표다. startsAtSlot은 0부터 세고 0은 지금이다. apps는 남은 앱만 담는다. 첫 성공 뒤 progress=1, apps는 한 개다. 빗나가거나 예약 패턴이 가리면 두 번째 보상이 없다. 완성한 응답만 patternCompleted=true. 그 밀기에 +150‰. 추가 청구 없음.

### 3. 버그 타임 (Bug Time, 29)

```json
{"specialStage":{"kind":"forecast_hunt","startsInSwipes":2,"activeMs":0,"bonusLeft":5}}
```

일반 밀기 48번마다 두 종류를 번갈아 연다. 시작 4수 전부터 1수 전까지 예고, 시작하면 startsInSwipes=0, activeMs는 남은 밀리초(최대 30000). 평소에는 객체를 생략한다. 기기 벽시계 기준으로 재실행·백그라운드 시간도 흐른다. 이 30초에는 배터리와 무료 밀기권을 쓰지 않는다. 버그 타임 중 밀기는 다음 버그 타임 예고를 당기지 않는다. 성공한 수에만 응답 stageBonusPermille=250, 최대 다섯 번이다. 이후에도 종료 전까지 무료다. forecast_hunt는 첫 폭발이 예고 앱일 때, spam_rush는 스팸을 직접 지울 때 성공한다. 러시에서는 스팸 바로 위아래의 서로 다른 앱도 윗앱으로 합친다. 스팸 자체 지급에는 러시 가산만 적용하고 정수로 내린다. 연쇄가 없거나 상한에 걸린 경우 실제 추가액이 0일 수 있다. 노트·판 보조·버그 타임은 더해서 한 번, 콤보는 이후에 적용하고 기존 지급 상한에서 자른다. 별도 지갑 지급이 아니다.

개발 서버 --growth-v1에서 /api/growthFixture?kind=hunt 또는 rush 후 두 번 밀면 해당 판이 시작한다. note는 id 4를 밀어 첫 음을 맞춘다. 현재 화면의 laneJudge는 st.judge, 버그 타임 접힘은 st.specialStage.activeMs를 읽는다. 새 장면 없이 노트 연결선, 판정 한 번, 남은 보너스 횟수만 표시하면 된다.

## 세트별 플레이 · 성장판 전용

기준 e55a14e5 이후 추가분. 아래는 서로 다른 상황의 응답 발췌다. setPlay가 없으면 기존 표시를 유지한다. 성장판 --growth-v1에서만 읽는다. 금액은 십진 문자열이며 실제 획득은 기존 지급 결과만 사용한다.

```json
{
  "setPlay":{"guardWait":0,"guardRecovery":3,"feverExtraMs":0,"forecastSteps":0,"followPermille":0,"cascadeReady":false}
}
```

- snapshot 및 state. guardRecovery가 양수이고 guardWait가 0이면 방어 준비 완료. guardWait는 남은 배터리 소모 밀기 수(스팸 제외)이며 덱에서 빼도 남는다. forecastSteps는 예고 적중 시 목표 추가 진도 상한. followPermille은 세 번째 물리 폭발에 더할 천분율이며 cascadeReady는 직전 밀기 성공으로 후속 기회가 있는지 표시한다. feverExtraMs는 다음 시작에 포함되는 시간이다.
- fever 성공 시 최상위 예시 `{"ok":true,"ignitionExtraMs":3000}`. 이미 durationMs에 포함된다. 덱을 바꿔도 진행 중인 피버는 연장하지 않는다.
- swipe.effectSources 항목 예시 `{"kind":"set","id":"firewall","refundedCells":1}`, `{"kind":"set","id":"relay","extraGoalSteps":2}`, `{"kind":"set","id":"cascade","followBeforeScaleP":"30","followBeforeScalePShort":"30","addedBeforeScaleP":"105"}`. 발동한 항목에만 추가된다. follow는 added의 일부다. 연쇄 보상에 합산하거나 두 번 표시하지 않는다. 목표는 한 번에 기본 1 + extraGoalSteps만큼 오른다. 다음 목표로 이월하지 않는다.
- 개발 서버에서 /api/growthFixture?kind=guardPlay 또는 relayPlay 후 id 4를 민다. cascadePlay는 같은 동작 후 준비 상태를 확인한다. ignitionPlay는 바로 fever를 호출한다. 그림이나 버튼을 새로 만들 필요 없이 처음에는 덱 설명과 기존 표시로 안내한다.
- [설명 원본](../content/star-play.v1.json) extraSec=feverExtraMs/1000, followPct=followPermille/10. [판정과 근거](set-play.md) §1~3.

## 12/18 판 선택·성장 안내·미루 (lead-queue 1~24)

### 1. 판 위 표시와 지급

본편 WebSession 기본값은 RuleSet.play(), 성장판은 growthV1()이다. 둘 다 9줄이다. 고정 시드 도전은 기존 규칙이다. 아래 예는 별개 필드의 자료형을 보여 준다.

```json
{
  "nextRefill":["alarm","weather"],"refillMatchCount":10,
  "spamHeatPermille":100,
  "boardGoal":{"id":1,"kind":"burst","target":22,"progress":4,"reward":{"cells":1}},
  "miruBond":{"hearts":6,"level":2,"memories":{"dare":1800000000000},"dareStreak":2},
  "miruDareReward":{"cells":1,"leftToday":1}
}
```

- nextRefill은 **이번 밀기와 다음 밀기**의 첫 물리 폭발에 대응하는 보충 앱이다. 같은 밀기에서 떨어질 두 줄로 그리면 안 된다. 덱 순환이며 밀기를 마칠 때마다 이동한다. 실제 폭발이 없으면 예고 줄도 떨어지지 않는다. 새 패턴 카드와 중단 규칙이 우선한다. 예약된 패턴이 있으면 필드를 생략한다.
- 첫 폭발이 예고 앱이면 같은 앱을 연속 보충한다. 첫 줄은 ×10이고 마지막 줄은 ×1이다. 메모가 Lv10 이상이면 한 쌍을 더 예약한다. 남은 빈자리와 중단 조건에 따라 실제 붙는 쌍은 다를 수 있다. 실제 행과 보상은 beats와 state를 사용한다. 겹샌드위치는 다음 7개 패턴을 ABABABA로 예약한다.
- spamHeatPermille은 이번 밀기 직전 스팸 3줄 이상이면 100, 그 외 0이다. 스팸을 직접 지우면 감액하지 않는다. 스팸 자체 지급과 연쇄 수입은 계속 분리한다.
- boardGoal은 burst(물리 폭발이 난 밀기 22회), chain3(물리 폭발 3회 이상인 밀기 14회)를 번갈아 준다. 배터리를 쓴 밀기나 첫 안내 무료 밀기가 해당한다. 기본은 한 번에 최대 1회(성장판 relay 추가 진도는 위 참조), 교환·피버·추가 무료 밀기 제외. 완료하면 배터리 1칸을 자동 지급한다. 가득 차면 예비분이다. 같은 회차에서 id가 증가한 응답만 축하하고 다시 청구하지 않는다.
- claimMiruDare(now)는 별도 인자 없이 화면에서 성공 확정 직후 한 번. 성공 응답 예는 `{"ok":true,"cells":1,"state":{}}`. Lv3 이상, 마지막 조작 60초 이내, 지난 지급보다 새 밀기, 8분 간격, UTC 하루 3회. 1회 하트 3과 배터리 1칸. 거절 시 cells=0. 본편 밖에서는 지급하지 않는다. 도전 종류·성공 판단은 화면에 있어 서버 검증을 보장하지 않는다.
- recordMiruBond(event,now)는 hello·pat·praise(UTC 하루 각 1·3·5회, 하트 1) 또는 dareFailed(연승 초기화)로 호출한다. 첫 기억은 Unix ms. 첫 폭발·피버·초기화·동기화는 코어가 남긴다. 저장 JSON의 account.miruBond가 정본이다. 동기화된 세이브에서 복원하고 화면의 기존 기기 하트에 더하지 않는다. 기존 기기 단독 기록은 자동 이관되지 않는다. **Android 호스트에 두 호출을 연결하고 변경 시 저장 필요.** 개발 서버에서는 /api/claimMiruDare, /api/recordMiruBond?event=pat 사용.

### 2. 다음 행동·성장

```json
{
  "resetAdvice":{"files":"12","filesShort":"12","stalled":true,"expectedSpeedupPermille":2500},
  "runRecords":{"current":{"lv10Ms":60000,"lv25Ms":null,"lv50Ms":null,"bestChain":6},"previous":null},
  "bestUpgrade":{"kind":"level","appId":"memo","gainPermille":125,"cost":"200","currency":"P","n":1},
  "setProgress":[{"setId":"firewall","tier":1,"owned":1,"need":2,"missingAppIds":["phone"]}],
  "nextActions":[{"kind":"deck","id":"phone","replaced":"memo","reason":"free_swap","currency":"P","cost":"0","costP":"0","gainPerMinPermille":50}]
}
```

- files는 현재 파일 견적, stalled는 최근 로그 성장률이 최고 대비 45% 이하일 때다. 신호가 없으면 false. 기존 resetSuggested와 달리 초기화 가능을 뜻하지 않는다. 예상 가속은 이전 벽까지 추정한 시간 비율의 역수(1000=동일, 없으면 null).
- 기록은 활동 밀리초다. 회차 종료 시 직전 기록 한 개를 남긴다. 미도달은 null. 새 필드가 없는 옛 저장에서는 최초 관측 시각을 사용한다.
- nextActions는 최대 3개. 즉시 피버·환생과 지정한 방전 목표를 우선한다. 무료 덱 교체(deck, id를 넣고 replaced를 뺌)는 활성 세트나 변이를 깨지 않는 경우만 제안한다. P 구매는 분당 덱 수입 증가량/비용을 비교한다. upgradeAll은 upgradeN의 n=all에 대응한다. P가 아닌 star·mutation은 별도 확인 시트로만 보낸다. currency=P|ticket|data|trial, cost는 해당 단위의 십진 문자열이다. costP=0만 보고 무료로 표시하지 않는다. 재화별 최고 효율 후보끼리는 분당 증가량으로 비교한다. 일시 효과를 상시 수입으로 추측하지 않으며 conditional_effect는 조건부로 표시한다. bestUpgrade는 level|star|mutation, 후보가 없으면 null. 앱 강화 묶음은 n을 표시한다.
- setProgress는 다음 단계(완성 시 마지막 단계)의 장착·성급 조건을 충족한 수 owned, 목표 총수 need, 미충족 앱 ID를 준다. 단순 보유와 구분한다.
- starDisplay.chance는 효과에 확률이 있을 때만 true. 강화 자체는 확정이다. rankForStar 성공 응답에 `{"fromRank":1,"toRank":10,"paidP":"1234"}`를 추가했다. deckUpgrades.lines[].label과 docs/content/star-labels.v1.json의 한·영 보조표를 사용한다. 영문 제목은 App upgrades.
- bm().passValues.month/Turbo/Ultra 및 activeSpeedPass에 activeIncomeBonusPermille(0/800/800), offlineTimePermille(1000/3500/8000)을 추가했다. 터보는 “플레이 수입 최대 +80% · 오프라인 정산 시간 ×3.5”, 울트라는 “플레이 수입 최대 +80% · 오프라인 정산 시간 ×8”. 부재 인정 시간 상한과 지급 상한이 있다. 게임 속도로 표기하지 않는다.

### 3. 일일 도전과 개발 전용 상태

- (12/22 바뀜: 위 "주간전 · 숙련도" 절의 성장 점수를 씀. 아래는 이전 식) 도전 원점수 R, 요일 기준 T. R≤T에서는 floor(1000R/T), 초과분은 1000+floor(1000 log10(R/T)). 10배면 2000점이다. maxWeeklyPointsPerDay=1000000은 전송 안전 한도다. 리플레이와 Functions를 함께 전환한다. 주간 정렬키가 4자리에서 7자리로 바뀌므로 비어 있는 새 UTC 주에 전환하거나 기존 L1 키를 재계산해야 한다. 구형 클라이언트의 상한 점수를 새 점수로 간주하지 않는다.
- 개발 서버 --growth-v1에서 /api/growthFixture?kind=값 호출. 현재 상태를 교체하므로 실제 계정 사용 금지. ticket은 Battery 1장·데이터 2000, trial/research는 game_blocks와 ott를 넣어 각각 체험·연구 가능, voucher는 star-1 교환권, syncRelease는 동기화 때 돌려받을 ★, challenge는 전용 판 진입 상태. setFire는 2번 스팸을 밀면 effectSources에 kind=set이 온다.

## 두 번째 세트 편성 미리보기 · 성장판 전용 선택 필드

12/14 · ccr-balance-port · [기존 화면 인계](../status/growth-screen-handoff.md) 기준 cc7d9688 이후 추가분이다. 진행 중인 1·2차 납품은 그대로 계속한다. 다음 통합 때 선택적으로 읽을 수 있다. 별도 저장 슬롯, 일괄 결제, 자동 교체는 없다.

현재 장착 목록을 그대로 전달한 deckPreview의 starPlans[]에서 이미 ★와 앱을 갖춘 다른 조합으로 바꿀 때 다음 값을 읽는다. 아래는 응답 일부다.

```json
{"id":"cascade","tier":2,"preservesBuild":"combinedPreview","preview":{"lost":["relay"],"lowerBasePower":false,"lostMutation":"game_blocks"},"combinedPreview":{"lost":[],"lowerBasePower":true,"lostSustain":[]}}
```

- preservesBuild는 기존 활성 세트의 단계와 현재 발동 가능한 변이(체험 포함)를 유지하는 후보의 필드 이름이다. preview, sustainPreview, combinedPreview 중 하나다. 같은 편성은 한 번만 그린다. 지킬 효과가 없거나 이미 목표를 달성했거나 후보가 없으면 생략한다.
- 각 후보에서 lostMutation은 착용 앱이나 동료가 빠져 작동이 멈추는 변이 앱 id다. 미포함 시 해당 손실이 없다. 연구권은 소멸하지 않는다. lost는 단계가 내려가는 세트 id 목록, lostSustain은 빠지는 행동력 관련 앱 id 목록이다. 보존 후보도 lostSustain을 확인한다.
- lowerBasePower는 현재 덱과 비교한 기본 수입 지표의 감소 여부다. 세트 발동·손실·이전 적립금이 포함된 실제 수입 예측값으로 쓸 수 없다. preservesBuild는 수입 우위나 자동 추천을 뜻하지 않는다.
- 플레이어가 후보를 선택하면 기존 apps 목록으로 교체 전후를 확인하고 수동 setDeck을 호출한다. 일일 도전과 기존 live 규칙에는 신규 필드가 없다. 계정 저장 변경 없음.

## 성장판 소모품 확인 · 운영 연결 전 필수

### 1. 견적

ccr-balance-port · growthEdition=1 전용. bm().items[]의 itemOffer는 지금 확인할 수단 하나만 제시한다. 보유 이용권을 우선하며 이때 데이터 구매 일일 한도 left가 0이어도 쓸 수 있다. 기존 price는 데이터 정가다. 최종 버튼은 itemOffer.canUse를 읽고 costData로 표시한다. 이용권 사용은 데이터 구매로 자동 전환되지 않는다.

```json
{"id":"Battery","price":10,"tickets":1,"itemOffer":{"quoteId":"<opaque>","payment":"ticket","costData":0,"canUse":true,"amount":"15","amountShort":"15","unit":"cells"}}
```

payment는 ticket 또는 data. amount는 십진 문자열이다. Battery는 충전 칸(cells), Warp는 상한 적용 뒤 포인트(P), Boost와 Overclock은 연장 분(minutes), BackupBoost는 다음 초기화 한 번(reset)을 뜻한다. reason은 canUse=false일 때 no_gain, already_active, daily_limit, insufficient_data, speed_covered 중 하나다. speed_covered는 지금 연장할 오버클럭 한 시간 전체가 동급 이상 속도 패스에 포함되는 경우다. 이용권도 차감하지 않는다. 전용 문구는 [원본](../content/star-copy.v1.json)의 item_* 일곱 개다.

### 2. 사용과 복원

상점과 배터리 도움말 모두 같은 견적을 쓴다. 버튼을 누른 시점에 사용자에게 보인 quoteId를 그대로 전달한다. 데이터로 결제하면 금액 확인을 받는다. 새로운 견적을 조용히 가져와 대신 결제하지 않는다.

```json
{"item":"Battery","quoteId":"<opaque>"}
```

브리지 제안은 buyItem → WebSession.buyItem(item,now,quoteId)다. 성장판은 실패 시 ok=false, reason=item_requote를 반환한다. 화면을 새로 읽고 다시 확인한다. 응답 유실 때 자동 재전송하지 않는다. 적용 여부는 재조회한 잔액과 보유량에서 확인한다. 구판은 기존 두 인자 호출을 유지한다.

```json
{"ok":true,"itemReceipt":{"item":"Battery","dataPaid":0,"dataLeft":100,"ticketsPaid":1,"ticketsLeft":0,"paidP":"0","paidPShort":"0","cells":15,"boostUntil":0,"overclockUntil":0,"backupBoost":false}}
```

두 until은 UTC epoch ms이다. 효과 표시에는 실제 영수증과 응답 state를 사용한다. 한 건 성공 시 계정의 itemSerial이 1 증가하며 다른 소모품 견적도 다시 읽는다. 기존 저장은 기본 0이다. 날짜, 환생 세대, 이용권 수, 한도, 수단, 단가, 지급량이 달라진 견적도 무효다. 같은 저장 계보에서의 재전송 방지이며 다른 기기의 오래된 세이브를 복원하는 충돌이나 Play 영수증 인증까지 해결하지는 않는다.

### 3. 구독 환산과 첫 세트

성장판 bm().passValues 각 행에 overclockCounted를 추가했다. false면 오버클럭 시간 지급은 유지하고 dataEquivalent와 valueX 환산에서 제외한다. 30일 내내 구독한 기준이다. 속도, 광고 제거, 환생 가치는 이 배수에 포함되지 않는다. pass_clock_excluded를 사용하고 이 값을 구독 전체 가치로 표시하지 않는다.

```json
{"Turbo":{"overclockCounted":false,"dataTotal":2100,"dataEquivalent":2100,"valueX":1.4}}
```

성장판 본편 snapshot().nearStarSet은 첫 조합까지 ★ 합계 한두 단계 남은 경우에만 선택적으로 온다. 보유 앱끼리 만들 수 있는 첫 조합 중 남은 ★가 가장 적은 하나를 고른다. 동점이면 코어 목록 순서다. 앱 재구매 전, 덱 변경 불가, 이미 어느 한 쌍이라도 ★ 조건을 갖춘 경우에는 나오지 않는다. 조합 달성 뒤에는 readyStarSets가 장착 가능 여부를 맡는다.

```json
{"nearStarSet":{"id":"firewall","tier":1,"stepsLeft":2,"missing":[{"app":"flash","current":2,"target":3},{"app":"phone","current":2,"target":3}]}}
```

덱 상세에서 set_first_steps의 {0}에 stepsLeft를 넣는다. ★ 단계 수와 실제 필요 강화권 수는 다르다. 눌렀을 때 현재 덱으로 deckPreview를 읽고 starPlans에서 동일 id·tier의 자격, 공동 비용, 교체 손실을 확인한다. 구매 가능 표시나 강제 팝업에 쓰지 않는다.

## 연쇄 편집 · 53e35293

ccr-balance-port · [규칙 및 재현 §1~3](relay.md) · growthV1에서만 사용. 기존 cascade와 별도 ID인 relay를 deckSynergies, deckSynergyProgress, readyStarSets, starPlans, starCombinations, effectSources에 같은 형식으로 노출한다. 순서나 세트 개수로 분기하지 않는다. 두 번째 물리 폭발에서만 relay, 세 번째 이후에만 cascade다. 한 밀기에서 둘 다 올 수 있다. value는 천분율, addedBeforeScaleP는 전체 배율·상한 전 가산액이며 지갑에 다시 더하지 않는다.

```json
{"effectSources":[{"kind":"set","id":"relay","tier":1,"unit":"burstPermille","value":250,"addedBeforeScaleP":"250","addedBeforeScalePShort":"250"}]}
```

deckPreview(현재 덱)의 starCombinations는 최대 11종이다. 애니빵이 겹치는 조합은 한 앱으로 계산한다. 개별 견적을 더하지 않는다. 장착 미리보기가 있을 때만 아래 세 필드를 추가한다. 두 값은 동일한 평가식의 기본 수입 추정치다. 조건부 폭발과 피버를 포함한 실제 결과는 달라질 수 있다. lowerBasePower가 참이면 교체 전 주의를 표시하고 기존 확인 절차를 유지한다.

```json
{"ids":["relay","cascade"],"ready":true,"beforePowerShort":"900","powerShort":"800","lowerBasePower":true}
```

한·영 원본은 [star-copy.v1.json](../content/star-copy.v1.json)의 star_relay, star_relay_pair, star_relay_trio, star_relay_shared, star_mix_tradeoff다. 결제·브리지·세이브 변경 없음.

## 첫 방어와 복합 덱 · 1c4d6dd2

ccr-balance-port · [비교 §1~4](set-routes.md) · growthV1 전용. 방어 1단계는 flash·phone, 2단계는 flash·phone·secret 순이다. 이름을 하드코딩하지 말고 members를 읽는다. [문구 원본](../content/star-copy.v1.json)의 star_mix, star_firewall_pair, star_counter, star_mix_budget을 사용한다.

### 1. 예산과 장착

현재 덱으로 deckPreview 호출 시 starPlans 각 단계에 preparation이 붙는다. 최종 요구 ★에 필요한 P 강화 전체를 센다. blocked는 Acquire(앱 미보유), PlayerLevel(상한 부족), AppRank(P 부족), null(앱 레벨 준비 가능)이다. 앞 두 경우 costP·costPShort는 null이다. 앱 구입가는 제외한다. funded는 슬롯, P, ★ 비용을 모두 만족한다는 뜻이다. 이미 장착했다는 뜻으로 쓰지 않는다.

starCombinations는 앱을 전부 소유하고 슬롯 수가 맞는 1단계 조합만 반환한다. 각 항목은 독립적인 대안이다. tickets와 data는 공동 지갑에서 데이터 사용을 최소화하는 한 경로다. payData에 없는 남은 단계는 강화권 경로다. 기존 단계별 확인과 quoteId를 그대로 쓰고 구매 뒤 다시 조회한다. ready는 ★ 조건을 갖췄다는 뜻이다. apps가 있으면 lost와 lostSustain을 확인하고 사용자가 선택할 때만 setDeck으로 보낸다. 다음은 발췌 예시다.

```json
{"starPlans":[{"id":"firewall","tier":1,"preparation":{"blocked":null,"costP":"0","costPShort":"0","slotsOk":true,"funded":true}}],"starCombinations":[{"ids":["firewall","ignition"],"blocked":null,"costP":"0","costPShort":"0","tickets":0,"data":0,"payData":[],"shortfall":0,"funded":true,"ready":true,"counterBp":100}]}
```

### 2. 실제 발동

snapshot·덱 미리보기에서 두 세트 동시 적용 시 activeCounterBp가 붙는다. 미적용 시 생략한다. 100bp는 피버 게이지 1%p다. swipe의 effectSources 중 kind=combination은 앱 ID로 조회하지 않는다. value는 명목상 최대치, addedGaugeBp는 포화 적용 후 실제 증가량이다. 양수일 때만 오며 화면에서 다시 더하지 않는다.

```json
{"effectSources":[{"id":"counter","kind":"combination","unit":"gaugeBp","value":100,"addedGaugeBp":42}]}
```

## 후반 계단 · a36638bc

`ccr-balance-port` · [설계와 시뮬 §1~3](deep-steps.md). growthV1에서만 추가한다. 문구 원본은 [star-copy.v1.json](../content/star-copy.v1.json) 중 rank_major 이하 7개다. 기존 요청·영수증·저장 형식은 유지한다.

- panel.apps[].nextStep의 majorRank는 100부터 다음 50단위 앱 레벨이다. majorWithinCap은 현재 앱 레벨 상한 이내인지, majorMultPermille은 해당 계단 자체의 배율(‰)이다. 현재부터 목표까지의 총수입 증가율과 다르다. 일반 nextStep.remaining과 혼동하지 않는다.
- starDisplay.breakpoint는 현재 ★ 미만족 시 다음 ★3 또는 ★5의 effect와 requiredPeak를 준다. dataTotal과 ticketTotal은 남은 단계를 전부 각 수단으로 살 때의 총액이다. 합산하거나 바로 결제하지 않는다. 한 단계 결제는 starOffer를 쓴다. 아래는 시계 ★0의 일부다.

```json
{"breakpoint":{"effect":{"stars":3,"condition":"base","amount":"30"},"requiredPeak":35,"ticketTotal":12}}
```

- deckPreview(현재 덱).starPlans[]의 tier=2에 mastery가 붙는다. depth는 보유 기록에 따른 단계이고 active는 실제 장착 적용 여부다. nextValue 단위는 같은 계획의 unit이다. 세 앱의 별과 최고 기록을 각각 보여 준다. 다음 예시는 방어 세트다.

```json
{"id":"firewall","tier":2,"unit":"gaugeBp","value":102,"mastery":{"depth":2,"active":true,"nextPeak":400,"nextValue":110,"members":[{"app":"flash","peak":200,"starsLeft":0,"equipped":true},{"app":"secret","peak":200,"starsLeft":0,"equipped":true},{"app":"phone","peak":200,"starsLeft":0,"equipped":true}]}}
```

- 실제 적용값은 deckSynergies[].value와 effectSources[].value에 이미 포함된다. 다시 더하지 않는다. 충전 실적은 addedGaugeBp다. 준비된 조합을 자동으로 장착하거나 결제하지 않는다.

## ★ 설명과 구매 계약 · 5cae100b

`ccr-balance-port` · 12/13. 성장판의 ★ 확인 요청은 이 절을 우선한다. 게임 규칙·설명 원본·거래 판정은 주도 세션이 관리하고 화면 세션이 렌더링과 호스트를 연결한다. 기존 화면의 문구를 기준으로 보상 규칙을 제한하지 않는다.

### 1. 설명 원본

- [앱별 원본](../content/star-effects.v1.json)은 앱 68종, 기본 조건 68개와 조건 변화 7개를 담는다. [공통 문구](../content/star-copy.v1.json)는 현재 58종이다. 빌드 시 별도 사전으로 가져오고 기존 규칙과 성장판 문구를 섞지 않는다. 표시 언어는 ko 또는 en이다.
- `growthEdition=1`일 때 `panel.apps[]`, `bm.premium[]`, `starReceipt`에서 `starDisplay`를 읽는다. 단계별로 `effects[starDisplay.app][step.condition][lang]`에서 {amount}만 step.amount 문자열로 교체한다. 단위·부호는 원본에 있다. 화면에서 곱하거나 나누지 않는다. 다음 단계의 조건은 현재와 다를 수 있다. next가 없으면 최고 단계다. 해당 앱의 기본 역할은 기존 앱 설명에서 참조하되 강화로 변한 수치나 조건은 starDisplay를 우선한다. 옛 수치가 있는 한 줄 요약을 병기하지 않는다.
- `chainPoints`가 있고 "0"이 아니면 같은 단계의 수치로 star_charge를 덧붙인다. green만 star_charge_own을 쓴다. 피버 중·이미 가득 찬 상태에는 추가 충전이 없다. 발동 확률이 바뀌는 앱은 star_chance_note를 함께 쓴다. 구매한 ★는 확정으로 오른다.
- `starReceipt.previous`는 결제 직전, `starReceipt.starDisplay.current`는 적용 직후다. 영수증의 next는 그다음 구매 후보이므로 방금 얻은 효과로 표시하지 않는다.

```json
{"starDisplay":{"app":"game_match","current":{"stars":2,"amount":"1.46","condition":"base"},"next":{"stars":3,"amount":"1.6","condition":"any_count"}}}
```

애니빵의 예에서 ★2는 기본 수량으로 첫 연쇄 시 ×1.46, ★3은 수량과 무관하게 첫 연쇄 시 ×1.6이다. ★4에서도 any_count가 유지된다. ★5는 second_chain이다.

### 2. 지불 확인과 오류

`bm.premium[]`에서 자격을 충족한 경우에만 다음 견적을 받는다. 잠김·최고 단계·일일 도전에서는 견적이 없으므로 결제 버튼을 활성화하지 않는다. 구매 직전 bm을 읽는다. 아래는 시계 첫 ★에 2장과 데이터 1,000을 보유한 예시다. 견적 문자열은 예시로 줄였다.

```json
{"id":"alarm","starDisplay":{"app":"alarm","current":{"stars":0,"amount":"0","condition":"base"},"next":{"stars":1,"amount":"8","condition":"base"}},"starOffer":{"targetStar":1,"data":{"cost":75,"canPay":true,"quoteId":"<data>"},"vouchers":{"cost":2,"canPay":true,"quoteId":"<tickets>"}}}
```

1. P 자격 구매는 아래 §성장 통합 1차의 rankForStar로 끝낸다. 이후 bm을 갱신한다. 별 결제와 연달아 자동 실행하지 않는다.
2. 별 견적은 데이터 또는 공용 강화권을 전액 쓰는 기존 두 경로다. 해당 수단의 canPay가 참이어야 한다. 수단을 바꾸면 비용과 결제 확인을 새로 보여 준다. 한 단계 비용을 두 수단으로 나누거나 부족분을 자동 전환하지 않는다.
3. 강화권은 `premium({app:"alarm",voucher:1,targetStar:1,quoteId:"<tickets>"})`, 데이터는 `premium({app:"alarm",voucher:0,targetStar:1,quoteId:"<data>"})`로 전달한다. Android 연결은 WebSession.premium(app, voucher, now, targetStar, quoteId)이며 voucher는 명시적 1 또는 0을 검증 후 Boolean으로 전달한다. quoteId는 앱·다음 ★·재화·비용·환생 세대를 묶는 견적 식별자다. 외부 결제 영수증이나 인증 수단으로 사용하지 않는다.
4. 코어가 자격과 잔액을 다시 검사한다. 견적 누락·불일치·잔액 부족이면 `{"ok":false,"reason":"star_requote"}`다. 자동 재시도 없이 bm을 다시 읽는다. 응답 유실 때도 현재 ★와 지갑을 재조회한다. 성공한 경우에만 실제 차감량을 보여 준다.

### 3. 교체할 화면 설명과 발주 경계

|기존 사용처|성장판에서 사용할 원본과 인수|
|---|---|
|renderPremium, tier_value, value_to|기존 배율 계산 제거. starDisplay.current와 next, starOffer 사용|
|any_app_to_2_for, each_that_app_s_value, first_help_premium|공통 문구의 같은 키. ★2까지 무료·고정 두 배 표기 제거|
|chip_voucher, premium_voucher_1|각각 bm.starterVouchers, bm.rookieVouchers|
|data_voucher_1_boost_overclock|starterData, starterVouchers, starterItemCounts.Boost, starterItemCounts.Overclock|
|300_now_7_daily_for|rookieNow, rookieDays, rookieDaily, rookieVouchers. rookieDaysLeft는 구매 기한이다|
|출석·미션·보상·강화권 잔액|공통 문구 voucher_name, voucher_2, voucher_3. 실제 지급 수량 사용|

화면 세션은 개발 서버 `--growth-v1`에서 먼저 연결한다. 새 계정·복원·초기화 호스트를 같은 규칙으로 전환하고, 성장판에서 옛 배율 설명이나 구형 구매 호출로 돌아가지 않는다. 이번 커밋은 호스트·템플릿·화면 사전·이미지를 바꾸지 않는다.

## 성장 통합 1차 · a31b967e

`ccr-balance-port` · [성장 규칙과 검증 §1~4](growth-v1.md). 운영 기본값에는 적용하지 않았다. 앱을 켤 때와 복원·새로 시작할 때 모두 같은 규칙을 써야 한다. 기존 호스트에서 전환하기 전에 아래 계약을 연결한다. 새 필드가 없으면 기존 경로를 유지한다.

### 1. 확인 전

서로 다른 상태의 응답에서 필요한 부분만 뽑은 예시다. 비용과 견적은 형식 예시이며 클라이언트에 고정하지 않는다.

```json
{"growthEdition":1,"appRankCap":50,"starPlansAvailable":true,"readyStarSets":[{"id":"firewall","tier":1,"activeTier":0,"toEquip":["flash","phone"]}]}
```

- `snapshot().readyStarSets`는 현재 덱이 유효하고, 보유 앱만 바꿔 끼워도 지금보다 높은 단계가 되는 조합을 종류별 최고 단계 하나씩 담는다. 달성하면 사라진다. 일일 도전 중에는 필드 자체가 없다. 시그널만으로 장착하지 않는다. 사용자가 선택하면 현재 덱 그대로 `deckPreview`에 보내 `starPlans`에서 id와 tier가 같은 항목의 preview, sustainPreview(있을 때), lost, lostSustain을 비교한다. 최종 확인 후에만 기존 setDeck을 호출한다.
- `panel().apps[].rankPath`, `bm().premium[].rankPath`를 공유한다. 아래는 앱 레벨이 부족할 때다. gate는 acquire(재구매 포함), player_level(이번 판 상한), app_rank(P 강화), ready(자격 충족)다. ★5이면 다음 별 관련 필드가 없다. rankGoal은 현재 회차에 P 강화로 달성할 수 있는 다음 자격이 있을 때만 온다. deckPreview.starPlans[].members[].rankGoal도 같은 견적을 쓴다. app_rank와 계획표의 AppRank는 대소문자가 다르다.

```json
{"rankPath":{"owned":true,"cap":12,"peak":1,"gate":"app_rank","targetStar":1,"rankRequired":10,"voucherCost":2,"canUseData":false,"canUseVouchers":false,"rankGoal":{"app":"alarm","kind":"star","fromRank":1,"toRank":10,"costP":"1250","costPShort":"1.25K","canBuy":true,"quoteId":"<opaque>"}}}
```

### 2. 확인과 지급

- 호스트에서 `rankForStar({app,quoteId})`를 WebSession.rankForStar(app, quoteId, now)로 전달한다. kind가 star 또는 mutation이어도 **P만** 차감한다. 수량과 가격은 코어가 재계산한다. ok=false 및 reason=rank_requote면 다시 읽고 직접 재확인한다. 금액은 십진 문자열로 유지한다.
- 다음 단계에서 `premium({app,voucher:1,targetStar:1,quoteId})`을 WebSession.premium(app,voucher,now,targetStar,quoteId)에 연결한다. voucher=1은 공용 강화권, 0은 데이터다. 각각 canUseVouchers와 canUseData를 사용한다. 잔액이 부족할 때 결제 수단을 자동으로 전환하지 않는다. targetStar가 없거나 이미 달성했다면 실패한다. 응답 유실 시 재조회한다. 성공 시 새로 발급된 영수증의 차감 수량과 실제 효과만 표시한다.

```json
{"ok":true,"starReceipt":{"app":"alarm","from":0,"to":1,"dataPaid":0,"vouchersPaid":2,"dataLeft":0,"vouchersLeft":0},"telemetryEvent":{"kind":"star_upgrade"}}
```

- starReceipt에는 starEffect, starEvolution, deckSynergies, deckSynergyProgress도 들어간다. 일괄 수입 ×2 표시는 제거한다. 피버 앱은 rankPath의 `chainMinBursts=2`, `requiresOwnBurst`, `chainChargeBp`, `nextChainChargeBp`를 함께 읽는다. 12bp는 게이지 0.12%p다. 실제로 오른 양은 기존 밀기 정산을 쓴다.
- `bm()`의 예시는 `{"starterVouchers":5,"rookieVouchers":5,"voucherData":28}`이다. 수량과 1장 환산 데이터를 구분한다. 기존 starterValue·rookieValue에는 이미 수량이 반영돼 있다.
- 변이 후보는 rankPath.mutationCategory(Media 또는 Daily), mutationPartner(현재 같은 덱에 해당 계열 동료가 있는지)를 추가로 준다. 이것만으로 결제 가능 여부를 판단하지 않는다. 기존 mutationTrial과 prestigeExchange의 실제 후보를 사용한다. buyDeckUpgrade, startMutationTrial, researchMutation, assignPrestigeStar, assignPrestigeMutation과 초기화·동기화 선택 전달도 운영 전환 전 호스트 연결 대상이다.

### 3. 재현

`./gradlew --offline -p core run --args="serve 8765 ../app/src/main/assets/game --growth-v1"` 실행 후 개발 서버에서만 `/api/growthFixture?kind=first` (시계 ★1 직전), `kind=set` (방어 조합 장착 직전), `kind=mutation` (변이 앱 레벨 80)을 쓴다. 현재 개발 상태가 교체되므로 실제 저장과 분리한다. 세 가지 모두 선택과 확정을 대신하지 않는다. 운영 호스트에 이 경로를 넣지 않는다.

## ★ 세트 선택과 행동력 보존 · 3fe898ed · 33360bf8

`ccr-balance-port` · WebSession.snapshot / deckPreview. JVM 개발 서버의 `--star-mode=PathTen`에서만 새 계획을 사용한다. 일일 도전, 운영 기본값, 구버전에서는 신호가 없으면 숨긴다. 새 브리지나 저장 필드는 없다.

1. snapshot().starPlansAvailable이 true일 때 덱 비교를 열면서 기존 deckPreview에 현재 deckApps[].id를 순서대로 보낸다. 매 밀기나 매 프레임에 호출하지 않는다.
2. 현재 덱이면 starPlans에 세 세트 × 두 단계가 온다. 아래는 부분 응답 예다. 미완성인 단계는 preview가 없다. members[].gate는 Acquire(이번 판 구매), PlayerLevel(앱 레벨 한도), AppRank(앱 강화), Ready(★ 자격), Equip(미장착), Complete(장착 완료)다. nextRank는 다음 ★에 필요한 일반 레벨이다.
3. keepData는 데이터 최소, keepTickets는 보유 데이터 안에서 강화권 최소이며 불가능하면 null이다. payData에 지정된 앱과 ★만 데이터로 지불하고 나머지 미보유 단계는 강화권을 쓰는 견적이다. shortfall은 최소 데이터 경로의 부족액이다. 견적은 자격 획득을 전제하고 지불은 기존 premium에서 한 단계씩 확인한다.
4. preview는 기본 수입 우선안이다. lostSustain에 행동력 앱이 있고 지킬 수 있으면 sustainPreview도 같은 형식으로 온다. removed는 빠지는 앱, lost는 약해지거나 꺼지는 세트 ID다. power는 기준 P/분 십진 문자열, powerShort는 축약값이다. 실제 연쇄 수입은 포함하지 않는다. 임의 덱 미리보기에도 deckSynergies와 deckSynergyProgress가 온다. 사용자가 고른 경우에만 기존 setDeck에 apps를 그대로 전달한다. 원래 덱 유지를 허용한다.
5. recentMoves는 이번 실행·회차에서 최근 성공 입력 최대 30개다. opportunities는 연쇄의 세 번째 이상 실폭발, 피버의 게이지 획득 가능한 두 번째 이상 실폭발, 방어의 게이지 획득 가능한 스팸·전화 직접 제거를 각각 입력당 한 번 센다. 포화와 장착 여부를 차감하기 전 기회 수다. 표본 0은 기록 없음이다.

```json
{"starPlansAvailable":true,"deckApps":[{"id":"alarm"},{"id":"weather"},{"id":"memo"}]}
```
```json
{"starPlans":[{"id":"cascade","tier":2,"activeTier":0,"unit":"burstPermille","value":750,"recentMoves":24,"opportunities":6,"keepData":{"tickets":263,"data":100,"payData":[{"app":"game_match","star":1}]},"shortfall":0,"keepTickets":{"tickets":0,"data":8720,"payData":[{"app":"game_match","star":1},{"app":"game_match","star":2},{"app":"game_match","star":3},{"app":"game_match","star":4},{"app":"game_match","star":5},{"app":"mail","star":1},{"app":"mail","star":2},{"app":"mail","star":3},{"app":"mail","star":4},{"app":"tube","star":1},{"app":"tube","star":2},{"app":"tube","star":3},{"app":"tube","star":4}]}}]}
```

## 공용 ★ 강화권과 앱 성장 자격 실험 · 11eddb78

`ccr-balance-port` · `core/src/main/kotlin/com/graviton94/notificationcleaner/core/WebSession.kt`의 putRankPath·premium. JVM Path 및 PathTen 전용이다. 운영 기본값과 일일 도전에는 이 필드를 요구하지 않는다. Android 브리지는 변경하지 않았다.

- snapshot().appRankCap은 이번 판의 앱 레벨 상한이다. panel().apps[]의 보유 앱과 bm().premium[]에 rankPath를 추가한다. 아래는 PathTen에서 상한 150, 7티어 앱 ★1, 강화권 3장인 경우의 부분 응답이다.
- cap·peak·rankRequired는 각각 이번 판 상한, 해당 앱 역대 최고 레벨, 다음 ★에 필요한 앱 레벨이다. atCap은 이번 판 P 강화 제한, eligible은 현재 보유와 ★ 자격 충족 여부다. voucherCost·voucherShort는 필요 장수와 부족 장수다. bm의 voucherOk는 자격과 잔액을 모두 확인한다. ★5에서는 targetStar부터 eligible까지의 다섯 필드를 생략한다.
- 변이 후보에만 mutationRankRequired·mutationRankMet·mutationSyncsLeft를 준다. unitsToFive와 dataToFive는 각각 남은 모든 단계를 한 결제 수단으로만 살 때 필요한 총 장수와 데이터다. 변이 자체 비용은 제외하며 합산하지 않는다.

```json
{"id":"game_monster","rankPath":{"cap":150,"atCap":false,"peak":20,"targetStar":2,"rankRequired":20,"voucherCost":12,"voucherShort":9,"eligible":true,"mutationRankRequired":100,"mutationRankMet":false,"mutationSyncsLeft":2,"unitsToFive":108,"dataToFive":3595}}
```

실험용 premium 예시는 `{"app":"game_monster","voucher":1,"targetStar":2}`다. 위 잔액에서는 실패한다. voucher=0도 목표 단계가 필수다. 누락·재전송으로 현재 ★+1과 달라지면 차감하지 않는다. 운영 전환 전에만 화면에서 목표 단계를 명시해 연결한다. starGaugeOverflow를 따로 켠 경우 swipe의 effectSources[].addedGaugeBp에 보존된 추가분을 bp 단위로 준다. 100bp는 1%p다.

## 별 고유 효과 실험 · 7f226975 · 운영 비활성

`ccr-balance-port`의 `core/src/main/kotlin/com/graviton94/notificationcleaner/core/WebSession.kt`에서 추가한 JVM 실험용 읽기 값이다. 구동 방법은 `docs/balance/star-evolution.md` §5 참고. 새 요청과 저장 필드는 없다. 운영 Off와 일일 도전에서는 추가 필드를 기대하지 않는다.

- `panel().apps[]`와 `bm().premium[]`의 앱별 예시다. 기존 `permille`은 실험에서 1000이다. `starEffect.next`는 다음 수치이며 ★5에서는 null이다. `starEvolution`은 ★3과 ★5의 효과를 미리 보여 준다. `condition`이 없으면 강도만 변한다.

```json
{"id":"game_match","starEffect":{"kind":"conditionalPermille","stars":3,"value":1600,"next":1750},"starEvolution":[{"stars":3,"value":1600,"reached":true,"condition":"any_count"},{"stars":5,"value":2100,"reached":false,"condition":"second_chain"}]}
```

- `snapshot()`의 조합 일부를 발췌한 예시다. Sets와 RankSets만 내린다. 장착과 등급이 모두 맞아야 하며 완성된 조합은 progress에서 빠진다. `missing`은 부족한 멤버만 나타낸다.

```json
{"deckSynergies":[{"id":"cascade","tier":1,"unit":"burstPermille","value":250}],"deckSynergyProgress":[{"id":"cascade","nextTier":2,"missing":[{"id":"game_match","required":5,"stars":3,"equipped":true}]}]}
```

- `swipe().effectSources`는 밀기별 중복 없는 출처 단서다. 앱의 기존 발동 표시도 들어가며 상한으로 실익이 없을 수 있다. 실제 지급 원장이나 모든 할인·획득 내역으로 쓰지 않는다. `addedGaugeBp`는 상한을 적용한 추가 게이지다. 100bp가 1%p다. `addedBeforeScaleP`는 이후 배율·상한 적용 전 추가분이며 `earned`에 다시 더하지 않는다. 금액은 십진 문자열을 유지한다.

```json
{"effectSources":[{"id":"ignition","kind":"set","tier":2,"value":55,"unit":"gaugeBp","addedGaugeBp":40}]}
```

```json
{"effectSources":[{"id":"cascade","kind":"set","tier":1,"unit":"burstPermille","value":250,"addedBeforeScaleP":"75","addedBeforeScalePShort":"75"}]}
```

## 스팸 문자 직접 지급 · 기존 밀기 응답

일반 판의 직접 밀기에서 기존 비트가 예를 들어 `{"t":"swiped","id":2,"kind":"Spam","earned":"25"}`로 온다. `earned`는 그 줄의 실제 지급 P를 담은 십진 문자열이며 밀기 총액에 이미 포함된다. 뒤의 `burst`는 앱 연쇄 몫이다. 화면에서 다시 더하지 않는다. 피버의 기존 지급 규칙은 유지한다. 새 요청·필드·저장 이관은 없다. 계산 기준은 `docs/balance/spam-text-actions.md` §4에 있다.

## 이름과 배포 호환 기준

앱 이름은 기본 영어 **Do Not Disturb!**, 한국어 **방해 금지!**다. Android 설치 ID는 디버그 빌드까지 `io.github.graviton94.donotdisturb`를 사용한다. Kotlin 네임스페이스는 `com.graviton94.notificationcleaner`다. adb의 컴포넌트 이름은 `io.github.graviton94.donotdisturb/com.graviton94.notificationcleaner.MainActivity`이며, `scripts/android-smoke.py`가 같은 설치 ID를 `balance_smoke`, 프로세스 조회, `run-as` 저장 검증에 전달한다. [프로젝트 인수인계 `8aca804`](https://github.com/graviton94/donotdisturb/blob/8aca804/docs/HANDOFF.md) · [공개 사이트](https://graviton94.github.io/donotdisturb/)

Firestore 동기화에서 쓰는 저장 데이터는 `SaveCodec` JSON 버전 1이다. 배포 상품 ID는 인수인계 문서를 따른다. Play Billing의 지급 ID는 구매 토큰이며, AdMob 광고의 `ad-` 지급 ID는 SDK가 보상을 확정한 뒤 발급한다. 기존 `fakead-` 기록의 광고 원장 이관을 유지한다. 복귀, 업적, 일일 도전, BM 응답의 기존 필드와 단위를 유지하고 새 필드만 추가한다.

`main` 병합 시점에 Android 광고 SDK의 `earned` 콜백과 디버그 스모크의 테스트 영수증 경로를 각각 유지했다. 출시 빌드에서 SDK의 보상 확인을 실제 `ad-` 영수증으로 코어에 연결하는 작업은 화면 호스트에 남아 있다.

## 앱 효과 후속 수 파일럿

v3 본편에서 `appEffectRefresh`를 명시적으로 켜면 밀기 응답의 `beats` 배열에 `appSetup`이 올 수 있다. 일반 빌드의 기본값은 꺼짐이다. JVM 개발 서버에서 여섯 효과를 함께 쓰려면 `serve 8765 ../app/src/main/assets/game --app-effects`, 후속 수만 쓰려면 `--app-effects=Jelly`를 사용한다. `Airbnb`는 일일 보상, `Other`는 남은 네 효과만 켠다.

`--app-effects=Dance`는 틱특 단독, `AdditiveDaily`는 일일 보상 합산, `DailyCarry`는 합산과 두 환생 뒤 날짜 유지 시험이다. 세 모드의 응답은 기존 `burst.effect`와 정산 필드를 사용한다. [검증 기록](app-effect-follow-through.md)

```json
{
  "t": "appSetup",
  "app": "game_jelly",
  "nextId": 2,
  "matchIds": [1, 3],
  "row": {"id": 3, "kind": "App", "app": "game_match", "count": 1}
}
```

`app`은 발동한 앱 ID다. `nextId`는 지금 밀면 합체가 가능한 **줄 ID**다. `matchIds`는 위에서부터 나열한 합체 대상 줄 ID다. `row`는 교체한 줄의 기존 `row()` 형식 전체다. 예시에는 일부 필드를 표시했다. 챗GTP 힌트는 `row`가 생략된다. 최종 판은 밀기 응답의 `state.rows`를 기준으로 한다. 다음 밀기, 판 교체 또는 ID 불일치에서 안내를 끝낼 수 있다. [검증과 적용 판정](app-effect-refresh.md)

`--app-effects=JellyGuide`의 쿠키크러쉬 `appSetup`은 기존 판을 읽어 주므로 `row`가 생략된다. `JellyRescue`는 판의 한 줄을 바꾸는 보완안을 대조할 때 사용한다. [쿠키크러쉬 안내 검수](jelly-rescue.md#4-기존-연쇄-수를-읽어-주는-검수-후보)

```json
{"t":"appSetup","app":"game_jelly","nextId":2,"matchIds":[1,3]}
```

## 오프라인 보너스

`bm()`과 `snapshot`에 같은 `offlineBonus` 객체를 추가했다. `bm().state`와 다른 응답의 상태 스냅샷에서도 읽을 수 있다.

| 필드 | 단위와 의미 |
|---|---|
| `offlineBonus.rewardBonusPermille` | 가산분 천분율. `700`은 광고 시청 또는 패스 공통 +70% |
| `offlineBonus.ultraBonusPermille` | 가산분 천분율. `500`은 울트라 추가 +50% |
| `offlineBonus.ultraWithPassMultiplierPermille` | 울트라 가입 시 총배율. 활성 구독이 없어도 상품 카드에 표시할 수 있다. |
| `offlineBonus.adActive`, `adLeftMs` | 광고 시청 유효 여부와 남은 밀리초. UTC 기준 시청일과 다음날에 유효 |
| `offlineBonus.passActive`, `passLeftMs` | 패스 공통 혜택 유효 여부와 남은 밀리초. 터보와 울트라 포함 |
| `offlineBonus.ultraActive`, `ultraLeftMs` | 울트라 추가 혜택 유효 여부와 남은 밀리초 |
| `offlineBonus.rewardActive` | 광고 시청 또는 패스 중 하나 이상 유효 |
| `offlineBonus.multiplierPermille` | 현재 정산 총배율. 기본 `1000`, 공통 혜택 적용 시 `1700`, 울트라와 중첩 시 `2550` |

광고 기록과 패스가 둘 다 유효하면 공통 +70%를 한 번 적용한다. 울트라는 여기에 1.5를 곱한다. 총배율은 2.55배이고 기본 정산 대비 +155%다. 광고 버튼은 패스 공통 혜택과 남은 시간, 울트라 카드는 울트라 추가 혜택과 중첩값에 이 필드를 사용한다.

`offline(awayMs, now)` 응답에는 정산 시점의 `offlineBonus`와 `basePaid`, `bonusPaid`, `bonusPaidShort`를 추가했다. `basePaid` 및 `bonusPaid`는 `paid`와 같은 10진 문자열이다. `basePaid`는 동일 속도와 레벨 상한에서 광고·패스·울트라 가산분 없이 받을 값이다. `bonusPaid`는 정산에 실제 더해진 P이며, 상한에 걸리면 보너스가 활성 상태여도 0일 수 있다. 복귀 정산 화면에서는 `paidShort`와 `bonusPaidShort`를 사용한다.

## 기존 화면 및 저장 필드

`WebSession`의 `panel()`, `bm()`, 스냅샷, 스와이프 비트의 필드 이름과 타입, 단위는 기존과 같다. 화면에서 쓰는 상품 가격·지급량·효율의 데이터 소스를 `RuleSet.commerce`로 옮겼다. 월간·터보·울트라의 일일 데이터와 오버클럭은 앱 진입 및 구매에서도 정산한다. 스타터 카운트다운은 첫 세션 시작 시점을 보존한다. 저장은 기존 버전 1을 사용하고 기존 계정 필드를 그대로 읽는다.

디버그 APK에서 WebView CDP와 가짜 결제·광고 영수증을 활성화한다. 검증 스크립트는 서비스 화면의 버튼과 게임 브리지에 연결한다.

저장 내부의 광고 지급 번호는 버전 1에 선택 필드로 추가했다. 기존 `fakead-` 지급 번호는 첫 로드 때 최근 기록만 광고 원장으로 옮긴다. 결제 및 출처를 분류할 수 없는 기존 번호는 구입 원장에 남는다.

## 무한 성장 후보의 큰 수 계약

화면은 `…Short` 값을 그대로 표시한다. 정확값이 필요한 저장·공유용 데이터는 십진 문자열로 받는다. 사용 가능 여부와 기록 경신은 코어가 정확 정수끼리 비교해 불리언으로 내보낸다. `…Short`가 생기기 전의 화면은 기존 문자열을 소수로 바꾸지 않고 앞 세 자리와 문자열 길이로 표시할 수 있다.

| 응답 | 표시할 문자열 | 코어 판정 |
|---|---|---|
| `snapshot` | `walletShort`, `runEarnedShort`, `bestSwipeShort`, `filesShort`, `backupFilesNowShort`, `gbShort`, `cloudGbNowShort` | `canReset`, `canSync` |
| `snapshot.deckApps[]`, `snapshot.shopApps[]` | `upgradePriceShort`, `priceShort` | `canUpgrade`, `canBuy` |
| `panel.apps[]`, `panel.backupShop[]`, `panel.cloudShop[]` | `priceShort`, `price1Short`, `price10Short` | `canBuy`, `canUpgrade`, `canUpgrade10` |
| `panel()` | `nextLevelPShort`, `filesShort`, `gbShort` | 이미 계산된 숫자형 `levelProgress` |
| 스와이프와 비트 | `earnedShort`, `cappedShort`, `chipsShort`, `lostShort` | `newBestSwipe` |
| 복귀 정산 | `paidShort`, `basePaidShort`, `bonusPaidShort` | 실제 인정 시간과 EX 추가 정산은 아래 필드를 사용 |

기존 숫자 필드는 호환 범위를 유지하고, 파일·GB·그 가격처럼 이전에 숫자형이었던 필드의 정확값은 `filesExact`, `gbExact`, `priceExact`처럼 별도로 담는다. 화면은 이 값들을 문자열로 읽는다. 표기는 3유효숫자를 내림하며 기존 K·M·B·T·aa…zz를 사용한다. zz 뒤의 표기는 `1.23e+2043`처럼 십진 지수 문자열이다.

```json
{
  "walletShort": "1.23cn",
  "backupFilesNowShort": "2.4ab",
  "gbShort": "5.1M",
  "canReset": true,
  "canSync": false,
  "deckApps": [{"id": "memo", "upgradePriceShort": "1.24cn", "canUpgrade": false}]
}
```

### EX 상품 적용 후 추가할 계약

스와이프는 `exExtraP`와 `exExtraPShort`, 복귀는 `exExtraP`, `exExtraPShort`, `baseEligibleMs`, `eligibleMs`, `exExtraEligibleMs`를 낸다. 환생은 `paidFilesExact`, `paidFilesShort`, `exExtraFilesExact`, `exExtraFilesShort`를, GB 동기화는 `paidGbExact`, `paidGbShort`, `exExtraGbExact`, `exExtraGbShort`를 낸다. `exExtra…`는 동일 행동·상태에서 EX 없이 지급할 양과의 차이다. 이 수치에 이후의 복리 효과는 포함하지 않는다.

```json
{
  "earned": "1280000",
  "earnedShort": "1.28M",
  "exExtraP": "280000",
  "exExtraPShort": "280K",
  "newBestSwipe": true
}
```

```json
{
  "paidFilesExact": "1840000",
  "paidFilesShort": "1.84M",
  "exExtraFilesExact": "340000",
  "exExtraFilesShort": "340K"
}
```

위 큰 수 계약은 검증 후보용이다. 사용자가 선택한 B안의 EX 계정 연동은 운영 이식 승인 뒤 진행한다. [B안 검증 결과](B-CALIBRATION-REPORT.md)

## B안 복귀 표시 후보

`offline(awayMs, now)`의 `baseOfflineCapMs`, `offlineCapMs`, `exExtraOfflineCapMs`는 복귀 직전 상태에서 계산한 기본 상한, B 포함 상한, 둘의 차이다. `baseEligibleMs`와 `eligibleMs`는 실제 부재와 상한의 최솟값이며, `exExtraEligibleMs`는 이번 복귀에 추가로 인정된 시간이다. `exExtraPShort`는 정수 정산과 회차 지급 상한을 거친 실제 추가 지급의 표시 문자열이다.

```json
{
  "baseOfflineCapMs": 43200000,
  "offlineCapMs": 52020000,
  "exExtraOfflineCapMs": 8820000,
  "baseEligibleMs": 43200000,
  "eligibleMs": 52020000,
  "exExtraEligibleMs": 8820000,
  "exExtraPShort": "1.76M"
}
```

15시간 부재의 시험 응답이다. 화면 후보는 `EX 정산 상한 +147분`과 `이번 추가 인정 147분 · +1.76M P`를 표시했다. 6시간 부재는 같은 상한과 `이번 추가 인정 0분 · +0 P`였다. 기존 화면과 후보의 복귀 핸들러를 동일 응답으로 Chromium에서 비교했다. [화면 패치](../../tools/economy-sim/growth-loop/offline-display.patch) · [실측 결과](b-calibration-data/screen/rendered.json)

## 동기화 가속 검증 후보

`offline().awayMs`는 호스트가 전달한 실제 부재 시간의 밀리초다. 하한은 0이다. `paid`·`basePaid`·`bonusPaid`와 각 `Short` 짝, `offlineCapMs`, `baseOfflineCapMs`, `exExtraEligibleMs`, `exExtraPShort`, `offlineBonus`의 의미와 단위는 그대로 사용한다. 아래 15시간 복귀에서는 상한 14시간 27분을 빼면 초과 33분이다.

`basePaid`는 광고·패스 등의 추가 배율을 적용하기 전 지급액이며 EX는 그 안에 이미 반영돼 있다. `exExtraPShort`는 기존 시간 창 안의 효과와 시간 연장의 효과를 합친 비교값이다. 카드에서 `basePaid`와 `exExtraPShort`를 합치면 EX가 중복된다. 짧은 부재에서는 `exExtraEligibleMs`가 0이어도 `exExtraPShort`가 양수일 수 있다.

```json
{
  "awayMs": 54000000,
  "baseOfflineCapMs": 43200000,
  "offlineCapMs": 52020000,
  "exExtraEligibleMs": 8820000
}
```

수입을 이어받는 동안 `snapshot().carry`와 `panel().state.carry`에 같은 객체를 보낸다. `panel().carry`에서도 이 값을 읽을 수 있다. `ratio`는 채택 후보의 최초 계승 비율(0~1), `untilLevel`은 가산이 끝나는 레벨, `pPerSec`와 `pPerSecShort`는 현재 감쇄까지 반영한 초당 기준 수입의 정확값과 표시값이다. 실제 지급은 유효 스와이프, 활동 시간과 남은 P 상한을 같이 적용한다. 가산이 끝났거나 상품화하지 않은 규칙에서 `carry`는 생략한다.

```json
{
  "carry": {"ratio": 0.65, "untilLevel": 60, "pPerSec": "1240000", "pPerSecShort": "1.24M"}
}
```

## 규칙 B 출시 브랜치 추가 응답

| 응답 | 추가 키 | 값 |
|---|---|---|
| 스와이프 `burst.row` | `region` | `stock`, `asia`, `southeast_asia`, `west`, `global`. 와일드 두 줄은 가치 계산 앱의 권역을 사용 |
| 스와이프 `burst` | `tierMax` | 이 스와이프 직접 폭발의 최고 티어. 같은 스와이프 안 각 폭발에서 같은 정수 |
| 스와이프 `burst` | `synergy` | 적용된 권역·카테고리 중 큰 구성 배율 하나. 동률은 권역. `mult: 1.25`는 +25%. 덱 다양성 및 합성 상한은 이 표시 배율과 별도로 계산 |
| 스와이프 `burst` | `effect` | 발동한 코어 효과 앱 ID. 폭발이 없는 독립 이벤트는 이 목록에 포함하지 않음. 스와이프 전체 배율은 첫 폭발에 표시하고, 파동에 연동된 앱 효과는 관련 폭발에 귀속 |
| 스와이프 `wave` | `waveIndex` | 1부터 시작하는 파동 번호. 기존 `index`와 같음 |
| `snapshot` 및 상태가 포함된 응답 | `overloadReadyInMs` | 현재 시간부터 다시 파동이 가능한 시점까지의 밀리초. 0이면 시간 조건 충족 |
| `snapshot` 및 상태가 포함된 응답 | `autoIncomePermille` | 활성 자동 정리 지급 계수. 600은 60%. 과열 상한 전에 적용하며, 오프라인 효율과는 별개 |
| `offline()` | `awayMs`, `offlineCapMs`, `baseOfflineCapMs`, `basePaidShort`, `exExtraEligibleMs`, `exExtraPShort` | 실제 부재·정산 시점 상한·기본 상한·기본 지급 표기. 규칙 B 출시판에서는 기본과 실제 상한이 같고 EX 추가는 0 |

```json
{
  "beats": [
    {"t":"burst","row":{"id":1,"app":"green","region":"global"},"chain":1,"earned":"3200","tierMax":10,
      "synergy":{"kind":"region","key":"global","mult":1.25},"effect":["green"]},
    {"t":"wave","index":1,"waveIndex":1,"chain":2,"earned":"14400"}
  ]
}
```

`synergy.key`의 카테고리는 기존 `row.cat`의 `Social`·`Work`·`Daily`·`Media`·`Money` 키를 사용한다. `effect`와 `synergy`가 비어 있으면 그 키를 생략한다. 새 비트 타입은 없다.

`watchAd("OfflineDouble", adId, now)`가 당일의 가장 최근 양수 복귀 정산을 한 번 더 지급한다. 실제 추가분은 광고 레벨 상한을 적용한다. 한 세션의 제안은 한 번만 사용하며 공장 초기화·동기화 때 만료된다. 복귀 후 광고를 보는 동작과 당일·다음날 공통 +70%는 별도 효과다. v1.2 화면 병합본은 SDK 보상 확인 후 이 지면을 확인된 `ad-` 클레임으로 호출한다.

`bm()`은 `starterProductId`, `rookieProductId`, `passProductIds`로 Play 상품 ID를 제공한다. `passProductIds`의 키는 기존 청구 요청의 구독 종류다.

~~~json
{
  "starterProductId": "starter_pack",
  "rookieProductId": "rookie_pass",
  "passProductIds": {"month":"pass_monthly","Turbo":"pass_turbo","Ultra":"pass_ultra"}
}
~~~

`BestDouble`은 Lv20 이상에서 회차 최고 기록 P를 읽는다. 광고 확인이 늦어지는 동안 일반 스와이프가 생겨도 최신 스와이프 지급액으로 바뀌지 않는다. 광고 레벨 상한은 동일하다.

## v1.1 패스 가치

`WebSession.bm()`에 `passValues`, `starterValueX`, `rookieValueX`가 추가됐다. `passValues`의 키는 대소문자를 구분하며 `month`, `Turbo`, `Ultra`다. 금액은 원, 시간은 시간 단위, 나머지는 데이터 개수 또는 천분율이다. 월간의 속도·환생 천분율 0은 해당 추가 혜택이 없음을 나타낸다. 화면은 기존과 같이 월간의 추가 배율 행을 숨긴다.

```json
{
  "passValues": {
    "month": {
      "wonPrice": 5500, "dataNow": 300, "dataDaily": 60, "days": 30,
      "overclockHoursDaily": 3.0, "adFree": true, "speedPermille": 0, "prestigePermille": 0,
      "dataTotal": 2100, "dataEquivalent": 5700, "valueX": 22.8, "valueXDataOnly": 8.4
    },
    "Turbo": {
      "wonPrice": 33000, "dataNow": 300, "dataDaily": 60, "days": 30,
      "overclockHoursDaily": 3.0, "adFree": true, "speedPermille": 3500, "prestigePermille": 1750,
      "dataTotal": 2100, "dataEquivalent": 5700, "valueX": 3.8, "valueXDataOnly": 1.4
    },
    "Ultra": {
      "wonPrice": 99000, "dataNow": 300, "dataDaily": 260, "days": 30,
      "overclockHoursDaily": 3.0, "adFree": true, "speedPermille": 8000, "prestigePermille": 4000,
      "dataTotal": 8100, "dataEquivalent": 11700, "valueX": 2.6, "valueXDataOnly": 1.8
    }
  },
  "starterValueX": 10.2,
  "rookieValueX": 7.1
}
```

`valueXDataOnly`는 30일 모두 청구한 데이터의 기준가 환산이다. 월간 카드의 '최대 ×8.4 가치'는 이 값으로 표시한다. `valueX`는 오버클럭 90시간을 시간당 데이터 40으로 전부 환산한 비교 지표다. 광고 제거와 터보·울트라의 상시 배율은 두 환산에서 제외한다. 스타터와 초심자 패스는 기존의 선택권·소모품 포함 기준을 쓴다.

`packs[].id`, `starterProductId`, `rookieProductId`, `passProductIds`는 그대로 안내한다. 출시 상품 ID와 원화는 [Play 상품 등록 원본](../../tools/play/products.json)에 있다. `panel().syncLevel`의 기존 단위는 레벨이고 기본값은 75다.

저장 외피 버전은 1이며 규칙 버전은 5다. `backup.legacyAppUnlockLevel`은 이전 규칙에서 달성한 최고 레벨을 기록하는 선택 필드다. 값이 없는 새 저장은 0으로 취급한다. 기존에 열었던 앱은 업데이트 후에도 구입할 수 있고, 그 권한은 두 환생을 거쳐 유지된다.

## v1.2 낙하 연쇄

`swipe()`와 `auto()`의 `beats`에 `spawn`과 `chainEnd`가 추가됐다. 현재 판에서 붙은 줄은 이전과 같이 `merged` 뒤 `burst` 순서로 사라진다. `spawn`은 다음 폭발에 참여할 수 있는 중간 보충이다. `spawned`는 연쇄가 끝난 뒤 기존과 같이 남은 칸을 채운다.

| 비트 | 필드 | 재생 규칙 |
|---|---|---|
| `spawn` | `row`, `slot`, `chain` | `row.id`와 `row.app`는 기존 행 객체의 값이다. `slot`은 이 시점의 0부터 시작하는 도착 위치이며 현재는 맨 위인 0이다. 즉시 행을 삽입해야 뒤 `merged`나 `burst`가 같은 ID를 찾을 수 있다. `chain`은 떨어지기 직전까지 쌓인 연쇄 번호다. |
| `chainEnd` | `reason`, `chain`, `bursts`, `steps` | 한 번이라도 폭발한 스와이프에 한 번 나간다. `chain`은 튄더 가산 및 파동을 포함한 최종 표시 번호, `bursts`는 물리 폭발 횟수, `steps`는 폭발·중간 보충 작업 합계다. |
| `chainEnd.reason` | `natural`, `spam`, `wave`, `cap` | 더 닿는 쌍 없음, 스팸 차단, 과부하 파동 피날레, 안전 상한이다. `wave`는 마지막 `wave` 비트 뒤에 온다. |

큐글맵스가 다른 권역의 일반 앱과 실제로 합쳐져 폭발하면 그 `burst` 비트의 기존 `effect` 배열에 `"maps"`가 담긴다. 폭발의 점수가 상대 앱에 잡혀도 같은 표식을 준다. 같은 앱 두 줄이 붙거나 와일드로 합친 경우에는 이 표식이 없다. 큐글맵스 표시는 `burst.row.app`보다 `effect.includes("maps")`로 판별한다.

다음은 시드 1의 실제 응답에서 연쇄 비트를 추린 예다. 앞서 떨어진 행을 다시 합치고 터뜨리는 ID가 이어진다. [전체 응답](launch-v12-data/falling-swipe.json)

```json
{
  "chain": 2,
  "beats": [
    {"t":"merged","into":{"id":3,"kind":"App","app":"memo"},"from":5},
    {"t":"burst","row":{"id":3,"kind":"App","app":"memo"},"chain":1},
    {"t":"spawn","row":{"id":8,"kind":"App","app":"weather"},"slot":0,"chain":1},
    {"t":"spawn","row":{"id":9,"kind":"App","app":"weather"},"slot":0,"chain":1},
    {"t":"merged","into":{"id":9,"kind":"App","app":"weather"},"from":8},
    {"t":"burst","row":{"id":9,"kind":"App","app":"weather"},"chain":2},
    {"t":"spawn","row":{"id":10,"kind":"App","app":"memo"},"slot":0,"chain":2},
    {"t":"spawn","row":{"id":11,"kind":"App","app":"alarm"},"slot":0,"chain":2},
    {"t":"chainEnd","reason":"natural","chain":2,"bursts":2,"steps":6}
  ]
}
```

정산이 끝난 전체 판은 기존의 `state.rows`다. 화면은 낙하·합치기·폭발·파동의 순서를 유지하며 전체 재생을 6초 안에 압축할 수 있다. `cap`은 처리 안전 상한을 뜻한다. 지급액이 과열 보호로 잘린 경우에는 기존 `capped` 비트가 별도로 나간다. 숫자 필드 이름과 단위, 저장 외피 버전 1, 상품 ID 11개는 계속 사용한다.

## v1.3 입력 대기 판

`swipe()`·`auto()`는 기존 연출 비트를 재생한 뒤 마지막 `state.rows`에 맞춘다. 파동·스팸·상한에서 끝난 뒤에도 최종 보충과 OTP 만료로 드러난 줄을 한 번 검사하므로 입력을 기다리는 판에 합칠 수 있는 이웃은 없다. 최종 정리는 `merged`·`burst`·`wave`를 내보내지 않는다. 남은 알림 ID는 그대로일 수 있으며 `app`·`kind`는 `state.rows`가 최종값이다.

`offline()`·`snapshot()`·덱 변경 응답도 같은 판 조건을 보장한다. 이전 저장을 처음 열 때 코어가 판을 정리한다. 저장 외피는 버전 1이고 판 복구에 필요한 새 필드는 없다. [v1.3 검증](LAUNCH-V13-REPORT.md)

## v1.4 화면에서 여는 회차 내 성장 (화면 세션, 추가만)

출시 화면에 없던 엔진 경로를 연결했다. 새 메서드는 모두 `act()`를 거쳐 `{ok, state}`를 돌려준다. Android에서는 `Game.call(method, args)`, dev 서버에서는 `/api/<method>`로 호출한다.

| 메서드 | 인자 | 엔진 |
|---|---|---|
| `buyPro` | `app` | `Engine.buyPro` — 보유 앱, `proLevel` 이상, P 충분 |
| `buyEvent` | `card` (EventCard 이름) | `Engine.buyEvent` — 빈 카드 칸이 있으면 바로 장착 |
| `buyAssist` | `item` (Assist 이름) | `Engine.buyAssist` |
| `setCards` | `cards` (쉼표 목록) | `Engine.setDeck(s, s.active, cards)` — 앱 덱은 그대로 |
| `dnd` | 없음 | `Engine.activateDnd` — 방해 금지 카드 장착 시 위쪽 방해 금지 버튼 |

`panel()` 추가 필드:
- 보유 앱마다 `pro`(bool), `proLevel`, `proPrice`(미보유일 때)
- `proMultiplier`, `eventSlots`
- `cards`: `{id, unlockLevel, open, owned, equipped, price}` × EventCard 10종
- `assists`: `{id, unlockLevel, open, lv, max, price}` × Assist 4종
- `dnd`: `{equipped, left, activeMs}`

화면 위치:
- 강화 시트: 앱 줄마다 PRO 구매, 아래에 '알림창 강화'(어시스트)
- 덱 시트: '이벤트 카드 · 장착 n/m'(구매·장착·해제)
- 위쪽 방해 금지 버튼: 카드 장착 시 발동. 미장착이면 기존처럼 효과음 토글.

## v1.5 Lv124 이후 파동 정산

현재 또는 이전 회차에서 Lv124에 도달한 계정은 실제 과부하 파동의 스와이프 정산 여유를 8레벨 더 받는다. `capped` 비트는 확대된 여유를 적용하고도 잘린 P를 뜻한다. 지급 P와 최종 레벨은 기존 필드에서 읽는다. JSON 필드, 저장 외피, 연쇄 종료 비트의 뜻은 유지한다. [v1.5 결과](LAUNCH-V15-REPORT.md)

### v1.5 첫 동기화와 후반 전투 보정

새 회차의 덱 10칸은 Lv74에서 열리고, Lv73 저장에서 이미 장착된 열 번째 칸은 보존한다. 스냅샷 `slots`와 패널 `maxSlots`는 기존 칸을 같이 표시한다. 유효 초기화 19회 이후 백업 이벤트 슬롯을 두 번째로 구매할 수 있다. `swipe()`의 파동·개별 폭발·과열 데이터와 출석·미션 API는 같은 필드와 단위를 사용한다. [v1.5 운영 수치](LAUNCH-V15-REPORT.md)

## v1.6 화면 쪽 준비 (화면 세션, 11-28)
- **원격 조정**: 앱이 Remote Config 문자열 매개변수 `tuning_json`(평평한 JSON 객체, 기본 `"{}"`)을 읽는다.
  - 시작할 때 지난 실행에서 활성화된 값을 `WebSession.applyTuning(json: String)`으로 한 번 넣는다. 새 값은 백그라운드에서 받아 **다음 실행부터** 적용한다. 판 도중에는 숫자가 바뀌지 않는다.
  - 데이터 초기화·클라우드 복원으로 세션을 새로 만들 때도 다시 넣는다.
  - 코어의 `applyTuning(String)`을 직접 호출한다(v1.6 병합 뒤).
  - 키 이름·범위는 `docs/balance/remote-tuning.md`(밸런스 세션 작성)를 따른다. 범위 검사는 코어가 한다.
- **분석 이벤트 추가**(`track()`): `level_up{level}`, `chain{k,bursts,end}`, `buy_app`·`upgrade`·`buy_pro`·`buy_card`·`buy_boost`·`buyBackup`·`buyCloud`·`use_item`·`premium`·`attend`·`missions_claim`·`ad_reward_claim`, `reset{amount,level}`·`sync{amount,level}`, `offline_return{away_min,paid}`, `challenge_end{score,new_best}`. 더 필요한 이벤트는 KPI 정의서에 적어 주면 붙인다.
- **주간 순위 정산**: Functions `settleWeekly`가 월요일 00:10 UTC(한국 09:10)에 막 끝난 UTC ISO 주 판을 정산해 `weekly/{board}/results/{uid} = {rank, tier, of}`를 쓴다. tier는 `first`·`top10`·`top100`·`participant`(코어 grantWeekly와 같은 ID). 정산은 월요일 00:10 UTC(한국 09:10), 막 끝난 UTC ISO 주. 보상 수치와 `grantWeekly(claimId, tier)`는 밸런스 세션 몫이다. claimId는 `{board}`(예: `2026-W48-L1`, 주간전은 `-C1`)를 쓴다.

## v1.6 도감·주간 지급·기간 한정 콘텐츠

`panel().book`의 `owned`는 지금 활성화된 카탈로그에서 한 번이라도 보유한 앱의 수다. 기본 앱과 백업으로 기억된 앱도 포함한다. 버전 1 옛 저장에 수집 이력이 없으면 현재 회차 보유 앱부터 센다. 화면의 출시 전 도감 목록은 회차별 `apps[].owned`를 쓰므로, 수집률·보상 자격은 새 `book.owned`로 표시한다. 개별 항목은 `book.collectedIds`를 현재 카탈로그의 앱 ID와 대조한다. 회차 보유 여부는 `apps[].owned`를 계속 읽는다.

```json
{"book":{"owned":3,"total":60,"collectedIds":["alarm","memo","weather"],"milestones":[{"at":10,"reward":{"data":0,"pieces":1,"vouchers":0},"claimed":false}]}}
```

`claimBook(at)`를 일반 게임에서 호출한다. `owned >= at && !claimed`일 때 받기 버튼을 켠다. 반환은 기존 동작의 `{"ok":true,"state":{…}}` 형식이며 이후 `panel()`과 `meta()`를 새로 읽는다. 같은 목표를 다시 청구하거나 도전 중에 호출하면 `ok:false`다. 앱 수·마일스톤·이미 청구 여부는 초기화·동기화·저장 로드 뒤에도 유지된다.

`grantWeekly(claimId, tier)`는 **검증된 서버 지급을 받는 네이티브 호스트**가 호출한다. 웹 JavaScript 액션 목록에는 두지 않는다. 구간 ID는 `first`(1위), `top10`(2~10위), `top100`(11~100위), `participant`(101위 이상, 그 주 유효 점수 제출자)다. 각각 조각 8·5·3·1개를 지급한다. 지급 ID는 서버에서 계정과 마감 UTC ISO 주 기준으로 한 번 만든다. 인증 인자와 바인딩은 [v1.7 주간 정산 계약](#주간-정산-계정-경계)을 사용한다. 리그별 순위를 계산하더라도 같은 계정에는 그 주에 자격이 있는 최고 구간 1건을 보낸다. 재전송·구간을 바꾼 동일 ID는 추가 지급하지 않는다. 표시 순위와 같이 높은 점수 인원 수에 1을 더하므로 동점은 같은 구간을 받는다. 현재 클라이언트 제출 점수는 서버에서 결과를 검증하는 함수가 붙을 때 지급에 사용한다. 서버 지급 확인은 지급과 원장 기록을 포함한 저장이 끝난 뒤 한다. Firebase 계정 충돌 또는 새 기기에서는 서버의 권위 있는 주간 지급 기록을 유지한다.

`WebSession.applyTuning(json)`은 신뢰된 네이티브 브리지에서만 호출한다. 값, 날짜 형식과 되돌리기는 [원격 조정 계약](remote-tuning.md)을 따른다. 도전 중에도 호출할 수 있으며, 일반 게임에 돌아오면 반영된다. 적용·주간 지급은 기존 세션 잠금 안에서 호출한다. 세션 교체나 기기 재실행 뒤에는 캐시된 최신 JSON을 호스트가 다시 전달한다.

```json
{"liveEvent":{"id":"chain_week","title":"연쇄 주간","startsAt":1795824000000,"endsAt":1796428800000,"leftMs":604800000,"bonusBp":1200}}
```

`snapshot().liveEvent`와 `panel().state.liveEvent`는 활성 기간의 일반 게임 응답에서만 생긴다. 기간은 UTC epoch 밀리초이고 `bonusBp`는 자격 스와이프의 가산 bp다. 활성 중 성공한 스와이프 결과는 `liveEventExtraP`(정수 문자열)와 `liveEventExtraPShort`(표시 문자열)를 같이 준다. 실제 지급이 0일 때 둘 다 0이다. 기존 비트와 지갑 필드는 그대로 읽는다. 이벤트 종료 시 `snapshot()`을 갱신하면 배너를 내릴 수 있다.

[코어 API 원본](../../core/src/main/kotlin/com/graviton94/notificationcleaner/core/WebSession.kt)
- **이벤트 표시(화면, 11-28)**: `snapshot().liveEvent`가 있으면 판 아래쪽에 배너(제목, 규칙과 가산 %, 종료까지 남은 시간)를 띄운다. 스와이프 응답의 `liveEventExtraP`가 0이 아니면 배너 위에 "이벤트 +N P" 칩이 잠깐 뜬다. 제목·규칙 문구는 화면 키(`event_chain_week` 등)를 쓰고 코어의 `title`은 쓰지 않는다. 개발 서버 `/api/tune?json=…`로 원격 값을 넣어 볼 수 있다.

## v1.6 분석 이벤트 — 화면·플랫폼 구현 (11-28)
`live-kpi.md` 요청 목록을 넣었다. 웹은 `track()` → `GameBridge.log` → Firebase Analytics, 네이티브는 `Telemetry.event`.

| 이벤트 | 보내는 곳 | 파라미터 | 비고 |
|---|---|---|---|
| `game_session_start` | 웹 | `session_id, trigger(launch/resume)` | 본게임 시작, 백그라운드 30분 넘으면 `resume`으로 새 세션 |
| `session_summary` | 웹 | `session_id, foreground_ms, active_ms, swipes, profile(free/pass)` | 백그라운드로 갈 때마다 체크포인트. 세션별 마지막 값이 최종 |
| `economy_summary` | 웹 | `session_id, wallet_start_log10, wallet_end_log10, physical3, manual_swipes, event_id` | **요청과 다름**: 활성·오프라인·잘린 P 분리는 화면이 알 수 없어 지갑 시작·끝 로그로 대신했다. 분리가 필요하면 코어가 세션 누계를 snapshot에 내줘야 한다. `tuning_revision`도 아직 없다. |
| `ftue_exit` | 웹 | `outcome(done/skip), step, elapsed_ms` | 첫 실행 시각부터 |
| `level_up` | 웹 | `level, highest, mode` | 한 번의 스와이프에서 여러 단계 올라도 마지막 값 1회 |
| `app_first_buy` | 웹 | `app, tier, mode` | 도감 `collectedIds`에 없던 앱을 산 때 |
| `reset`, `sync` | 웹 | `level, reward_log10, active_ms` | **요청과 다름**: `lifetime_log10`는 snapshot에 없어 뺐다 |
| `chain` | 웹 | `physical, waves, k, end, actor(player/auto), mode, sample_rate(20)` | 1/20 표집 |
| `offline_paid` | 웹 | `away_ms, eligible_ms, paid_log10, bonus_bp` | `eligible_ms`·`bonus_bp`는 코어 응답에 있으면 그 값, 없으면 부재 시간·0 |
| `ad_show` / `ad_impression` / `ad_grant` | 웹 / 네이티브 / 웹 | `slot, attempt_id` / `slot, attempt_id` / `slot, attempt_id, outcome` | `attempt_id = ad-<slot>-<시각>`, 노출은 AdMob `onAdImpression` |
| `purchase_granted` | 네이티브 | `product, outcome, first, renewal` | 코어 지급·저장 뒤. `first`는 이 설치의 첫 성공 지급. 갱신 구분은 아직 `false` 고정 |
| `login_result` | 웹 | `method, outcome` | 기존 `login`(성공)과 함께 |
| `book_claim` / `weekly_grant` | 웹 | `at, pieces, data, vouchers` / `tier, pieces` | 지급 성공 뒤 1회 |
| `event_seen` | 웹 | `id` | 이벤트 배너를 처음 띄울 때 |

## v1.7 조각 교환소와 계정별 주간 지급

`panel().cosmetics`는 잔액과 전체 카탈로그를 함께 보낸다. 아이템 색·이미지·연출은 화면이 아래 ID로 매핑한다.

```json
{"cosmetics":{"pieces":12,"items":[{"id":"mint_shade","kind":"theme","cost":8,"owned":false,"equipped":false}]}}
```

| ID | 종류 | 문구 키 | 이름 |
|---|---|---|---|
| `mint_shade` | `theme` | `#cos_mint_shade` | 민트 알림창 |
| `paper_card` | `card` | `#cos_paper_card` | 종이 알림 카드 |
| `quiet_keeper` | `title` | `#cos_quiet_keeper` | 고요 관리자 |
| `lime_chain` | `chain` | `#cos_lime_chain` | 라임 연쇄 |
| `midnight_shade` | `theme` | `#cos_midnight_shade` | 자정 알림창 |
| `glass_card` | `card` | `#cos_glass_card` | 유리 알림 카드 |
| `night_curator` | `title` | `#cos_night_curator` | 심야 큐레이터 |
| `violet_chain` | `chain` | `#cos_violet_chain` | 보라 연쇄 |

`buyCosmetic(id)`는 조각을 차감하고 보유권을 한 번 준다. 구매 직후에는 장착 버튼을 별도로 쓴다. `equipCosmetic(id)`는 이미 보유한 해당 종류의 장착품을 교체한다. 성공과 거절 응답은 기존 `{ok,state}` 형식이다. 재구매·잔액 부족·미보유 장착·같은 장착 재요청·도전 중 호출은 `ok:false`다. 지급과 보유는 한 저장으로 기록한다. `snapshot().cosmeticLoadout`은 장착품이 있을 때 `{"theme":"mint_shade","chain":"lime_chain"}`처럼 종류별 ID를 반환한다. 업적 칭호 목록은 그대로 쓰고 교환소 칭호는 `cosmeticLoadout.title`에서 함께 표시한다. 계정 저장은 초기화·동기화 후 유지된다.

### 주간 정산 계정 경계

서버 조회 경로는 `weekly/{YYYY-Www-L1}/results/{uid}`(주간전은 `-C1`)이고, 입력의 순위판 ID는 그대로 쓴다. 코어는 순위판에서 UTC ISO 주(`YYYY-Www`)를 추출하고 인증된 세이브 소유자 지문과 묶어 `weekly:hash(week:ownerKey)`로 저장한다. 같은 계정·주에 리그 ID가 바뀌어도 1회다. `participant`는 참가 보상이며 정산은 월요일 00:10 UTC다.

1. 호스트가 세이브 선택과 인증 상태를 확정한 후 기존 세션 잠금 안에서 `bindWeeklyAccount(currentUid)`를 호출한다. 게스트 세이브는 해당 계정에 귀속시키기로 확정했을 때 한 번 바인딩한다. 다른 소유자 세이브는 `false`를 반환하므로 그 계정의 세이브를 로드한 뒤 바인딩한다.
2. 네트워크 요청 **직전** UID를 캡처한다. 응답이 돌아온 뒤 현재 Firebase UID와 다시 비교한다. 세이브 선택·인증 콜백이 교차했다면 조회를 다시 한다.
3. 잠금 안에서 `grantWeekly(claimId = boardId, tier = result.tier, accountUid = capturedUid)`를 호출한다. 세션 바인딩과 조회 UID가 모두 일치해야 지급한다. 성공 후 지급과 원장을 함께 저장하고 화면 알림을 표시한다. UID는 로깅하지 않는다.
4. 로그아웃·계정 전환 시작 때 `bindWeeklyAccount(null)`로 세션 바인딩을 해제한다. 계정별 원장을 보존한 세이브로 바꾸고 소유자 지문 검증을 반복한다. 같은 설치 기기의 서로 다른 UID는 서로의 세이브·영수증을 복제하지 않는다.
5. 여러 기기가 동시 지급하는 경우 서버의 계정×주 지급 기록과 최신 저장을 함께 보호해야 한다. 호스트의 UID 재확인과 코어의 원장 검사는 동일 세이브 재전송·계정 전환에 대한 보장이다. 클라우드 저장 충돌에서 지급 후 저장이 덮어쓰이지 않도록 기존 앱의 계정 분리를 적용한다.

현재 `rankResult` 웹뷰 브리지는 서버 결과를 조회해 반환한다. 보상 적용은 위 신뢰된 네이티브 흐름에서 호출한다. 두 API의 JavaScript 노출 범위는 도감/꾸미기 상태 조회와 조각 상점 동작이다. 원격 적용·주간 계정 바인딩·주간 지급은 신뢰된 호스트에서 호출한다.

### 초반 가격과 복귀 정산 주말

스냅샷의 `openingUpgradeScalePermille`은 저장에 잠긴 실험군 값이다. 재실행과 새 회차 진입 뒤에도 비교군 식별자로 유지한다. 적용 가격은 이전과 같은 `price1`, `price10`, `maxN`을 읽는다. 새 설치의 첫 상태 조회 전에 호스트가 제한 시간 내 활성화된 Remote Config를 적용한다. 현재 이전 실행 캐시 방식은 첫 설치 실험군 전달을 별도로 연결해야 한다.

이벤트 `return_weekend` 활성 시 `state.liveEvent`는 `minHighestLevel:124`와 `offlineEfficiencyDeltaPercent`를 더 제공한다. `bonusBp:0`은 수동 스와이프 가산이 없음을 뜻한다. 같은 이벤트 창의 `offline()`에 `liveEventExtraP/liveEventExtraPShort`를 함께 내려준다. 기본 보상·광고/패스 보너스 계약은 그대로 사용하고 이벤트 고유 추가 P는 이미 지급 합계에 반영되며 별도 설명 줄로 표시할 수 있다.

[코어 WebSession.kt](../../core/src/main/kotlin/com/graviton94/notificationcleaner/core/WebSession.kt) · [가격과 이벤트 운영 범위](remote-tuning.md)

## v1.8 장기 성장과 요일 도전

`panel().growth`와 `meta().growth`를 추가한다. `active`는 설치 UTC 일에서 84일이 지난 일반 계정을 표시한다. 기존 `achievements`·`titles`·`missions`·`missionsDone`은 그대로 읽는다. `growth.achievements[]`의 `rank/nextRank`와 `apps[].nextUpgrade.stage/nextStage`는 숫자로 표시한다. 업적 계정의 기존 칭호는 등급 1을 의미하며 기지급 조각은 반복 지급하지 않는다. 새 목표 화면은 `canClaim`을 먼저 확인한다.

```json
{
  "growth": {
    "active": true,
    "achievements": [{
      "id": "FirstReset", "rank": 2, "nextRank": 3, "goal": "4", "goalShort": "4",
      "progress": "3", "progressShort": "3", "progressPermille": 750, "pieces": 1,
      "canClaim": false,
      "reward": {"rewardMinutes": 8.0, "actualRewardMinutes": 8.0,
        "rewardP": "8000", "rewardPShort": "8K", "incomePerMinuteP": "1000", "incomePerMinutePShort": "1K"}
    }],
    "missions": [{"id": "daily", "period": 20785, "claimed": false, "canClaim": false, "goals": [],
      "reward": {"rewardMinutes": 5.0, "actualRewardMinutes": 5.0,
        "rewardP": "5000", "rewardPShort": "5K", "incomePerMinuteP": "1000", "incomePerMinutePShort": "1K"}}]
  },
  "nextLevelP": "5400", "nextLevelPShort": "5.4K",
  "prestige": {"files": "2000", "filesShort": "2K", "filesNow": "20", "filesNowShort": "20"},
  "apps": [{"id": "memo", "nextUpgrade": {"stage": 30, "nextStage": 31,
    "goalP": "9000", "goalPShort": "9K", "clearGainP": "33", "clearGainPShort": "33",
    "progressPermille": 550, "canBuy": false}}]
}
```

- `claimGrowthMission("daily"|"weekly", now)`와 `claimAchievementRank(id, now)`는 `{ok, state, reward?}`를 반환한다. 지급 성공 응답의 `reward`가 정산 원본이다. P 표시와 실제 P가 다르면 과열 보호를 안내한다. 목표에 닿았어도 지급 가능한 P가 0이면 현재 회차에서 수입을 쌓은 뒤 다시 청구한다.
- `bm().incomeRewards.{warp,bestDouble?,offlineDouble?}`와 `panel().timedIncomeRewards.{birthday,call,mega?}`가 함께 쓴다. 광고 P의 현재 환산 분은 지금 제안된 기록·복귀 금액 기준이며 오래된 광고 제안은 계속 만료한다. 생일·통화·메가앱의 판 정산은 다른 수입과 상한을 공유한다.
- `snapshot`의 `walletShort`, `filesExact/Short`, `backupFilesNowExact/Short`, `gbExact/Short`, `gbNowExact/Short`와 `panel().prestige`의 정확 문자열 쌍을 쓴다. 여기서 `/Short`는 예를 들어 `filesExactShort`다. 구 숫자형 값은 Long 표현 범위에서 투영한다. `backupShop[]/cloudShop[]`의 `repeatable, priceExact, priceExactShort, canBuy`로 구매를 판정한다. 기존 최대 단계 값은 기본 구간의 값이다.
- 4개 신규 이벤트는 `state.liveEvent.{descriptionKey, eligible, rewardMinutes, reward}`를 내고, 실제 추가 P는 기존 `liveEventExtraP/Short`로 낸다. 이벤트 기획은 [live-calendar.md](live-calendar.md)에 있다.

### 일일 도전 L1

`meta().todayChallengeRule = {id, descriptionKey, league:"L1", swipes, maxWeeklyPointsPerDay:1000}`. 일일 도전은 `challengeStartV2(now)` 하나뿐이다(예전 `challengeStart`와 L0 점수는 12/23에 지움). `challengeEnd()`에는 `{ok, rule, utcDay, rawScore, rawScoreShort, weeklyPoints, state}`가 있다. 표시 가능한 값의 범위는 0~1000이다. (12/22부터 L1도 내 덱과 ★를 그대로 쓴다.)

Firestore는 UTC 날짜별 최고 L1 점수 한 개만 남기고 ISO 주의 최대 일곱 개를 합산한다. 동률이면 기록 일수, 일별 점수 내림차순 벡터, 주차별 안정 해시 순으로 정한다. UTC 자정에 먼저 접속할 수 있는 시간대에는 우선권을 주지 않는다. 한 계정의 같은 ISO 주는 코어 지급 원장에서도 한 번이다. 최대 두 번 시도하며 기존 도전 키 사용과 합산한다. UTC 자정이 60초 이내면 다음 날까지 기다린다. 절대 원점수와 다른 요일 점수는 한 리그의 순위 입력에 섞지 않는다. 자동 시작이나 순위 게시를 연결하기 전에 서버 쓰기 권한과 정산 군을 갱신한다.

| 키 | 한국어 |
|---|---|
| `#growth_rank_number` | 등급 {0} |
| `#growth_stage_number` | 강화 {0}단계 |
| `#growth_goal_next` | 다음 목표 |
| `#growth_daily_mission` | 오늘의 성장 임무 |
| `#growth_weekly_mission` | 주간 성장 임무 |
| `#growth_income_minutes` | 최근 수입 {0}분치 |
| `#growth_actual_income_minutes` | 지급 {0}분치 |
| `#growth_reset_active_time` | 초기화까지 활성 플레이 {0}분 |
| `#growth_sync_active_time` | 동기화까지 활성 플레이 {0}분 |
| `#challenge_rule_classic` | 일반 정리 P를 점수로 |
| `#challenge_rule_physical` | 물리 폭발 수의 제곱을 합산 |
| `#challenge_rule_burst` | 물리 폭발이 번 P만 합산 |
| `#challenge_rule_direct` | 직접 치운 줄의 P만 합산 |
| `#challenge_rule_budget` | 12번 밀어서 최고 P 달성 |
| `#challenge_rule_long_chain` | 한 번에 2폭발부터 가산 (12-23, 전에는 3폭발부터. 강한 덱은 60초 내내 0점인 날이 많았다. 무게 10 → 4) |
| `#challenge_rule_relay` | 한 번에 터뜨린 서로 다른 앱 수를 합산 |
| `#live_clean_relay_rule` | 물리 3폭발에서 최근 수입 0.03분치 |
| `#live_quiet_inbox_rule` | 스팸·경고 스와이프에서 최근 수입 0.04분치 |
| `#live_mixed_desk_rule` | 5분류 덱으로 2폭발에서 최근 수입 0.03분치 |
| `#live_burst_workshop_rule` | 물리 5폭발에서 최근 수입 0.05분치 |

L1은 월요일부터 위의 도전 7종 순서다. 하루 정규화 상한은 1,000점, 원점수 기준은 차례대로 700억 P / 180 / 500억 P / 40억 P / 250억 P / 18 / 65다. 30 UTC 주 동안 고정 제스처 간격 1.5초의 추천·무작위 플레이로 캘리브레이션했다. 전환 시 라이브에서 1,000점 포화와 요일별 순위 기여도를 다시 측정한다.

## v1.9 장기 성장·회계

`panel().growth`와 `meta().growth`의 기존 구조를 화면에서 사용한다. 활성 계정의 성장 미션은 `claimGrowthMission(period="daily"|"weekly")`, 업적은 `claimAchievementRank(id)`로 다음 한 단계만 받는다. `rewardMinutes`, `rewardP/rewardPShort`로 청구 전 미리 보기를 그린다. 청구 응답의 같은 P 필드는 실제 지급액이다. 앱별 `nextUpgrade`의 목표 P와 지우기 가산 P를 읽으며 실제 구매 가능 여부는 기존 코어 판정을 따른다.

장기 적립 P는 `snapshot.growthReserve/growthReserveShort`, 스와이프 응답은 `walletPaid/Short`, `growthReserveAdded/Short`, `growthReserveReleased/Short`를 추가한다. 기존 `earned`는 판 점수다. 적립 변화가 없으면 새 필드를 생략할 수 있다. 결제·도전·환생 입력에서 기존 필드 이름과 의미를 유지한다.

```json
{"earned":"18500","walletPaid":"19020","walletPaidShort":"19.02K",
 "growthReserveAdded":"1480","growthReserveAddedShort":"1.48K",
 "growthReserveReleased":"2000","growthReserveReleasedShort":"2K",
 "economy":{"activeP":"19020","offlineP":"0","cappedP":"0"}}
```

`economy`는 분석에 쓰는 큰 수 정수 문자열이고 화면 표기 대상은 아니다. `offline()`에는 실제 지급과 과열 손실이 같은 구조로 들어온다. 이전 복귀 계약 `paid/basePaid/bonusPaid`, `...Short`, `awayMs`, `offlineCapMs`, `baseOfflineCapMs`, `exExtraEligibleMs`, `exExtraPShort`, `offlineBonus`를 유지한다. 스와이프 적립의 계정 필드와 시즌 보유는 SaveCodec 버전 1에서 기본값으로 읽는다.

```json
{"ok":true,"prestigeReceipt":{"paid":"4000","paidShort":"4K","lifetimeLog10":5.172,"intervalActiveMs":1260000}}
```

## v1.9 도전 L1, 순위 정산과 칭호

일일 도전 순위판은 L1 하나다. 공개 전이라 예전 L0 판과 전환 날짜는 12/23에 코드·서버·보안 규칙에서 지웠다.

`meta()`의 `challengeLeague`, `todayChallengeRule`, `l1Keys`, `l1Best`로 진입 버튼과 규칙을 표시한다. `challengeStartV2`는 60초 횟수 제한 보드와 오늘의 규칙을 돌려준다. UTC 날짜가 끝나기 60초 전부터 새 입장을 막는다. L1 종료 예시는 다음과 같다.

```json
{"ok":true,"utcDay":20797,"rawScore":"82000","rawScoreShort":"82K",
 "weeklyPoints":74,"bestPoints":120,"newBest":false,"attempt":2,
 "titleId":"quiet_keeper","piecesGot":1}
```

일반 순위판의 공개 `weekly/{board}/scores/{maskedKey}`에는 `name,points,days,titleId,rankKey,at`만 둔다. `name`은 그 주에만 쓰는 `#`+6자리 가명이다. 토요일 등 각 UTC 날짜의 최고점 한 번씩을 주 7개 합산한다. 순위 동률은 참여일 수, 일별 고득점, 주별 가명 순이다. 기존 두 칭호 ID `quiet_keeper`, `night_curator` 또는 빈 값만 서버가 허용한다. 기록은 인증된 Callable에 당일 UTC에만 전송하며 보류분은 당일 같은 계정에서만 다시 보낸다. 개인 시도와 실명 대신 쓰는 인증 UID 연결은 공개하지 않는다. `results/{uid}`는 기존 받기 흐름과 계정별 청구를 재사용한다. 이 버전의 점수는 앱 코어 계산을 받아 범위·시도 횟수·계정만 서버가 검사한다.

## v1.9 조각 교환소 시즌 B

`panel().cosmetics.items[]`와 기존 구매·장착 동작을 재사용한다. 시즌 행에 `rarity,season,archive,endsAt,featured,rotation,available`을 추가한다. `available`은 기본 8종 보유와 공개 시각까지 코어에서 검증한다. 보관함은 출시 28일 뒤 값이 2조각 늘고 계속 살 수 있다. `cosmeticLoadout`에 `burst,trail,sound,backdrop` 키를 추가한다. 해당 키는 화면의 미리 보기나 시각·청각 효과에만 쓰인다.

```json
{"pieces":52,"items":[{"id":"firework_burst","kind":"burst","cost":16,
 "owned":false,"equipped":false,"rarity":"legendary","season":1,"archive":false,
 "endsAt":1799020800000,"featured":true,"rotation":1,"available":true}]}
```

[화면 키 원문](launch-v19-data/screen-ko-keys.tsv) · [코어 시즌 원본](../../core/src/main/kotlin/com/graviton94/notificationcleaner/core/Cosmetics.kt) · [운영 계약](remote-tuning.md#v19-게시와-복원)

## v1.9 화면 검수 후 추가

L1의 `rule` 객체에 `rawUnit`(`P` 또는 `count`), `rawTarget`(정수 문자열), `rawTargetShort`를 추가했다. `maxWeeklyPointsPerDay`와 묶어서 결과 카드에서 소수점 버림과 1,000점 상한을 설명한다. 예: 직접 정리 규칙의 `{"rawUnit":"P","rawTarget":"4000000000","rawTargetShort":"4B","maxWeeklyPointsPerDay":1000}`. 요일별 점수 공식과 기존 응답 필드는 유지한다.

`upgradeN("", "all")`은 덱에서 구매 가능한 앱을 현재 단계가 낮은 순서로 강화한다. 현재 단계 동률은 다음 단계 가격, 다시 동률이면 덱 순이다. 개별 강화 가격과 기존 응답 필드는 유지한다. 꾸미기 미리보기는 화면 내 장면이며 저장·게임 API에 새 입력을 만들지 않는다.

## v1.9 새 설치 검수 이후 추가

| 응답 | 추가 필드 | 소비 규칙 |
|---|---|---|
| `snapshot()` | `chargeEveryMs` | 현재 배속·배터리 상태가 반영된 밀기 에너지 한 칸의 회복 간격이다. `nextChargeAt - now`에서 다음 충전까지 남은 시간을 구한다. |
| `snapshot().shopApps[]` · `panel().apps[]` | `canBuy`, `priceShort` | 같은 코어 견적이다. 목표 칩의 “구매!”와 상점 버튼의 활성화에 같이 쓴다. |
| `panel()` | `upgradeAll={canBuy,shortfallP,shortfallPShort}` | 덱에서 살 수 있는 단계가 없으면 모두 강화를 비활성화한다. 부족분은 덱에서 가장 싼 다음 단계까지의 P다. |
| `snapshot()` | `activeSpeedPass={id,until,leftMs,speedPermille,prestigePermille}` | 활성 배속 패스에만 들어온다. 기간이 끝나면 이 필드는 사라진다. |
| `bm()` | `activeSpeedPass` + `dataDaily,dailyGranted,todayData?,extraFiles,extraFilesShort,recentRateP,recentRatePShort` | 내 혜택의 표시값이다. `todayData`는 그날 실제 지급된 양이다. 구버전 저장처럼 금액이 없으면 `dailyGranted`로 수령 여부를 표시한다. `recentRateP`는 최근 분당 관측 수입을 60으로 나눈 값이다. |
| `bm()` | `passTodayData` | 월간 포함 당일 실제 패스 데이터 지급량이다. 같은 UTC 날짜에 지급된 기록이 있어야 들어온다. |
| Android 결제 브리지 | `{ok:false,reason:"billing_required",state:{…}}` | Play가 준비된 뒤 웹의 옛 결제 경로가 호출됐을 때 반환한다. 웹은 상품 연결 상태를 읽어 다음 터치에서 Play 결제를 연다. |
| Android 복귀 브리지 | `takeOffline()` | 화면이 준비되기 전에 계산한 기존 복귀 정산 JSON을 한 번 꺼낸다. 보류한 응답이 없으면 빈 문자열이다. 지금까지의 `offline()` 필드와 정산식은 유지한다. |

예시 `snapshot()` 일부

```json
{
  "chargeEveryMs": 1200,
  "shopApps": [{"id":"flash","price":"400","priceShort":"400","canBuy":true}],
  "activeSpeedPass":{"id":"Turbo","until":1796200000000,"leftMs":900000,"speedPermille":3500,"prestigePermille":1750}
}
```

장기 숫자는 정수 문자열과 `Short`를 같이 쓴다. 환생 배속 가산 표시는 기존 초기화 정산 순서대로 `floor((배속 적용 전 파일) × 배속 천분율 / 1000) - 배속 적용 전 파일`이다. `SaveCodec`은 저장 버전 1을 사용하며 예전 저장에서 일일 지급량이 비어 있어도 열 수 있다.

## 실기기 피드백 — 시스템 바, 복귀, Play 패스

| 경로 | 추가 필드 또는 호출 | 값 |
|---|---|---|
| Android → 웹 | `setInsets(top,bottom,left,right,statusBar)` | CSS px. 몰입 모드의 잠깐 나타나는 시스템 바는 판을 밀지 않는다. 마지막 인자는 상태바가 숨겨져도 유지하는 높이다. |
| 웹 → Android | `Game.ready()` | 로딩 화면이 준비됐음을 한 번 알린다. Android 12 이상에서 시스템 스플래시를 닫는다. |
| `offline()` | `minimumAwayMs` | 기본 `300000`. 이 값 미만이면 `eligibleMs:0`, `paid:"0"`이다. Android는 정산 호출과 복귀 카드를 건너뛴다. |
| `bm()` | `passUntil`, `passExpiryEstimated` | 활성 패스 만료 시각은 UTC epoch ms, 비활성은 `0`. Play 클라이언트가 만료일을 주지 않아 월별 갱신일을 추정했으면 `passExpiryEstimated:true`다. |
| Android → 웹 | `onPassChanged()` | Play 조회로 지급 여부나 기간이 바뀌면 열려 있는 화면과 상단 배속을 다시 읽는다. |
| `snapshot()` | `powerBankReserve` | 보조배터리의 남은 초과 충전 칸. `energy`, `energyCap`, `chargeEveryMs`는 기존 단위를 유지한다. |

저장 버전은 1이다. 새로운 Play 패스 확인 표시와 보조배터리 잔량은 기존 저장에 없으면 기본값으로 시작한다.

## v2 앱 구매와 덱

`buy({ app, equip: 1 })`은 `{"ok":true,"state":{…},"equipped":true,"replaced":"weather"}`를 반환한다. 빈 자리나 미장착 구매에서는 `replaced`가 `null`이다. 구매한 앱이 가장 약한 장착 앱보다 약하면 보유만 한다. 같은 수입이면 가장 앞선 최약 슬롯을 교체한다. `equip`을 생략하면 기존 방식대로 빈 자리만 채운다.

`panel().apps[]`의 보유 앱에는 `incomeScore`(낮은 순서부터 1, 동률은 같은 값)와 `incomePerMinShort`가 있다. 수입 값은 1개짜리 알림을 분당 20번 지운다는 기준으로 강화·PRO·영구 효과를 반영한다. 슬롯은 `snapshot().deckApps` 순서로 그린다. `setDeck`은 받은 순서대로 저장한다.

## v2 수동 피버

대기 중인 `snapshot().fever` 예시
```json
{"gauge":100,"ready":true,"activeMs":0,"durationMs":10000,"multPermille":2000,"level":0}
```

`api('fever')`가 성공하면 `{"ok":true,"state":{"fever":{"gauge":0,"ready":false,"activeMs":10000,"durationMs":10000,"multPermille":2000,"level":0}},"beats":[{"t":"fever_start"}]}`를 반환한다. 종료 직후 `snapshot` 또는 밀기 응답의 `beats` 배열에 `{"t":"fever_end"}`가 한 번 추가된다. 피버 중에는 에너지가 0이어도 밀 수 있다. 화면은 `fever.activeMs`를 남은 시간 기준으로 쓴다. 백업 상점의 새 항목 ID는 `Fever`다.

### 덱 파워와 미리 보기

`panel()`의 `deckPower`는 현재 덱의 예상 P/분을 담은 정수 문자열이다. 덱의 앱이 같은 횟수로 밀린다고 보고 시너지와 세트 효과를 곱한 값을 평균 낸다. 화면에는 `deckPowerShort`를 표시한다.

`api('deckPreview', { apps: ['alarm', 'memo', 'weather'] })`는 저장을 건드리지 않는다. 예시 응답은 `{"power":"300","powerShort":"300","synergies":[{"kind":"cat","name":"생활","count":2,"pct":25}]}`다. 권역은 `region`, 분류는 `cat`이다. 보유하지 않은 앱이나 중복이 있으면 `{"ok":false,"reason":"deck"}`로 응답한다. 기존 쉼표 문자열도 받는다.

### 에너지와 자동 정리

`energyCap`은 30, `chargeEveryMs`는 60000이다. 보조배터리는 한 개에 15칸이다. `energy`에 전체 칸 수를, 자연 충전 한도를 넘긴 부분에 `powerBankReserve`를 보낸다. 예를 들어 30칸에서 두 개를 쓰면 `{"energy":60,"energyCap":30,"powerBankReserve":30,"chargeEveryMs":60000}`이다. 충전 광고는 자연 충전 칸에 최대 26칸을 더한다.

`auto` 호출과 `autoPausedUntil`, `autoIntervalMs`, `autoIncomePermille`, `overloadReadyInMs`, 최상위 `gauge` 필드를 제거했다. `hint`는 수동 밀기 추천으로 유지한다. 기존 복귀 카드 응답의 필드와 단위는 그대로 쓴다.

### 복귀 광고는 현재 정산에 한 번

광고 `OfflineDouble`은 제안한 정산의 실제 지급 P에 70%를 곱하고 소수점을 버린 금액을 한 번 준다. 기존 광고 지급 상한은 그대로 적용한다. 다른 광고나 이 광고가 다음 정산에 배율을 남기지 않는다. 기존 지급 ID와 하루 1회 제한은 그대로다.

`offline()`에 `adOfferAvailable`을 추가했다. 광고 버튼은 이 값이 `true`일 때 표시한다. 부재가 기본 300,000ms 미만이거나, 이미 받았거나, 정산액이 없거나, 패스가 켜져 있으면 `false`다. `bm().incomeRewards.offlineDouble`에는 받을 수 있을 때만 실제 가산액 견적이 들어간다.

`offlineBonus.adActive`와 `adLeftMs`를 제거했다. `rewardActive`, `passActive`, `passLeftMs`는 패스에만 적용된다. 월간·터보는 +70%, 울트라는 합계 ×2.55다.

첫 회차의 첫 60회는 배터리 없이 밀 수 있고 피버 게이지도 오른다. 일반 회차에서만 적용하며 에너지를 0에서 복구하기 위해 대기할 필요가 없다. 도전과 환생 이후에는 이 60회 혜택이 없다.

보조 강화 ID `Overload`와 업적 ID `Wave9`는 기존 진행 상태를 위해 유지한다. `Overload`는 폭발이 있는 밀기에서 단계당 피버 게이지 0.03%p를 더한다. `Wave9`는 피버가 켜진 동안 총 9회 밀면 달성하며 기존 획득 칭호는 그대로 표시한다.

## v3 성장 후보와 시즌 1 공개

기존 소비·장착 호출과 저장 버전 1을 유지한다. 조각 교환소 공개 조건과 피버 제목은 기본 모드에 적용된다. 새 성장 수치는 `RuleSet(progressionV3 = true)`에서 비교한다.

- `snapshot().cosmeticReveal[id]`에는 시즌 1의 `revealed`와 해당하는 경우 공개 시각 `revealAt`(UTC epoch ms)가 들어간다. `panel().cosmetics.items[]`에도 같은 필드를 둔다. `available`은 구매 조건까지 통과했을 때 참이다. `revealed: false`에서는 구매와 미리보기를 열지 않고 '다음 주 공개'를 표시한다. 이미 보유한 아이템은 표시·장착 상태를 유지한다.
- 첫 공개는 `firework_burst`(전설 폭발), `office_desk`(희귀 배경), `type_keys`(일반 소리)다. `pixel_burst`는 시즌 시작 7일 뒤에 공개한다.
- 성장 후보의 `snapshot().progressionV3`에는 `spamIntervalSwipes`, `spamCopyCap`, `feverNextStep`, 현재 덱의 `appsNextStep[id]`가 들어간다. 다음 계단이 있으면 `rank`와 `remaining`이 있다. 피버는 `extraDurationMs`와 `extraMultPermille`, 앱은 `multPermille`을 받는다. 앱 계단은 `panel().apps[].nextStep`에도 있다. `utilityNextStep[id]`에도 단계와 남은 횟수가 있고, 강화에 따라 `spamCopyCap`, `extraCapacity`, `extraIntervalPct`, `extraChargeCutMs`가 온다.
- 기존 `snapshot().energyCap`과 `chargeEveryMs`는 보유 단계가 반영된 실제 값이다. 신규 상점 키는 백업의 `SpamFilter`, `EnergyCap`과 클라우드의 `QuietHours`, `Recharge`다. 기존 백업·클라우드 구매 호출을 쓴다.
- 옛 업적 ID `Wave9`와 보조 강화 ID `Overload`, 백업 강화 ID `DeepOverload`는 저장 호환용으로 유지한다. 표시 이름은 '피버 질주', '피버 충전', '피버 점화'다. 옛 칭호를 저장에서 읽으면 새 이름으로 바꾸며 조각을 다시 지급하지 않는다.

```json
{
  "cosmeticReveal": {
    "firework_burst": {"revealed": true},
    "pixel_burst": {"revealed": false, "revealAt": 1797206400000}
  },
  "progressionV3": {
    "spamIntervalSwipes": 19,
    "spamCopyCap": 2,
    "feverNextStep": {"rank": 10, "remaining": 1, "extraDurationMs": 1000, "extraMultPermille": 100},
    "appsNextStep": {"memo": {"rank": 25, "remaining": 1, "multPermille": 2000}}
  }
}
```

### v3 반복 동기화 (시간제 이전 후보)

`panel().prestige.syncEntryLevel`은 이번 진입 기준 레벨이다. 첫 동기화는 기존 Lv75를 쓰고, 후보의 반복 동기화는 Lv19 도달 또는 이번 주기에 지급받은 백업파일이 필요하다. `syncActiveMs`에는 실제 밀기 사이의 충전 대기를 포함한다. 오프라인 정산을 사이에 두거나 충전 간격보다 5초 넘게 쉬면 그 간격은 적립하지 않는다. `syncGoalMs`, `syncCadenceReady`, `panel().canSync`를 함께 사용한다. 기존 `panel().syncLevel`은 첫 관문 값이다.

### v3 초반 앱 계단과 일괄 구매

앱 계단 후보에서 `snapshot().progressionV3.appsNextStep[id]`와 `panel().apps[].nextStep`에 `rank`(도달할 단계), `remaining`(남은 구매 횟수), `multPermille`(앱 자체 배율)을 제공한다. 같은 분야 앱이 덱에 둘 이상일 때의 추가 비율은 `categorySynergyPct`다. 이 값은 퍼센트포인트다.

```json
{"rank":7,"remaining":2,"multPermille":1048,"categorySynergyPct":5}
```

`price1`, `price10`, `maxN`, `upgradeN`의 형식은 그대로다. v3 후보는 500단계 이후 누적 가격의 차이로 일괄 구매를 계산한다. 단건·일괄·최대 구매의 할인과 실제 잔액이 일치한다.

### 환생 리듬과 동기화 잠금

`panel().syncMinResets`는 현재 규칙의 최소 초기화 횟수다. `panel().resets`가 이 수보다 작으면 `canSync`는 거짓이며 지급 견적은 0이다. 코어 동기화 호출에도 같은 잠금이 적용된다. 지급이 있는 공장 초기화만 횟수에 들어가며 동기화 뒤 0부터 다시 센다. `panel().syncLevel`은 v2 기준 레벨이다. v3 후보의 실제 레벨 조건은 `panel().prestige.syncEntryLevel`에서 읽는다. v3는 첫 판 시작 후 21일, 이후 동기화부터는 직전 동기화 후 3일의 최소 간격과 회차 개선 정체도 확인한다. 실제 버튼 활성화는 `canSync`를 읽는다. 옛 시간제 목표 키 `resetGoalMs`와 `syncGoalMs`는 호환을 위해 0이다.

`snapshot().prestigeRhythm`의 단위는 아래 예시를 따른다. 성장률과 회차 개선은 비교할 표본이 없으면 `null`이다. v2의 다음 판 시간·배율 예측은 `null`이다. v3의 값은 활동 중 이전 벽 재도달에 쓰는 이어받기 모델의 예상치다. 오프라인 지급으로 바로 받을 수 있는 수치를 뜻하지 않는다.

```json
{
  "prestigeRhythm": {
    "activeMs": 4320000,
    "growthRateRatioPermille": 230,
    "nextRunTimeRatioPermille": 420,
    "nextRunSpeedPermille": 2380,
    "cycleFileImprovementPermille": 350,
    "cycleFileYieldImprovementPermille": 120,
    "cycleLevelDelta": 2,
    "resetSuggested": true,
    "syncSuggested": false
  }
}
```

`growthRateRatioPermille` 230은 이번 판의 최근 활동 구간 성장률이 최고 구간의 23%라는 뜻이다. `cycleFileImprovementPermille` 350은 직전 지급 대비 +35%다. 추가 키 `cycleFileYieldImprovementPermille` 120은 활동 분당 파일 비중 수익률이 직전 판보다 +12%라는 뜻이다. 옛 저장처럼 비교 시간이나 기준 파일이 없으면 기존 지급 증가율로 계산한다. `resetSuggested`는 v2와 v3 모두 유효 밀기로 얕은 벽에 처음 진입하면 켜지고, 초기화나 동기화로 다음 판이 시작되면 꺼진다. 한 판 중에는 재점등하지 않는다. 셔터의 초기화 타일과 메뉴의 빨간 점에 사용한다. `syncSuggested`는 큰 벽과 해당 동기화 관문을 충족했다는 뜻이다. 실제 액션 활성화에는 `canReset`과 `canSync`를 쓴다.

### v3 첫 판과 게임 앱

`prestigeRhythm.resetSuggested`는 표시 전용 래치다. 초기 네 판은 관측 기준보다 최대 2활동분, 이후에는 최대 5활동분 앞서 확인한다. 실제 지급을 결정하는 얕은 벽 판정은 그대로 따로 계산한다. 초기화나 동기화 다음 응답에서 점이 꺼진다.

`panel().apps`에 `game_*` 8종이 기존 앱과 같은 구조로 들어온다. `cat`은 `게임`이고 시너지 ID는 `Game`이다. 해당 앱의 `minResets`는 평생 유효 초기화 목표이며 `resetsRemaining`이 남은 횟수다. `panel().lifetimeResets`로 평생 횟수를 읽는다. `panel().resets`는 종전대로 이번 동기화 주기의 횟수다. 횟수 안내는 `resetsRemaining`, 잠금은 `open`을 쓴다.

### 일일 도전 전용 판

`challengeStartV2`의 `state.rows` 및 `state.deckApps`가 전용 판이다. `snapshot().challenge` 및 `panel().challenge`도 도전 중에만 내려온다. `panel().state.challenge`는 snapshot과 같다.

```json
{
  "challenge": {
    "active": true,
    "endsAt": 1700000060000,
    "remainingMs": 60000,
    "batteryUnlimited": true,
    "deck": [{"id": "music", "name": "메롱", "level": 30}]
  }
}
```

덱은 UTC 날짜별 고정 6종이다. 예시는 한 항목만 적었다. `batteryUnlimited`가 참이면 배터리·피버 조작을 숨기고, L1의 요일별 횟수 제한은 기존 `state.challengeV2.swipesLeft`를 쓴다. 60초가 지나면 밀기가 `challenge_limit`로 거절된다. 도전 진입 키와 결과 점수·조각만 본편 계정에 반영한다. 본편 판·덱·지갑·레벨·환생 신호는 보관했다가 되돌린다.

### 스팸 전화 받기

`api('answerCall', { id })`는 판에 있는 전화 한 건당 한 번 적용한다. 응답은 `{ok, gaugeLostBp, state}`다. 예를 들어 `gaugeLostBp: 1000`은 피버 10%p가 줄었다는 뜻이다. 잔여 게이지가 부족하면 실제 차감량만 보낸다. 전화 줄, P, 에너지는 그대로이며 동일 ID 재전송이나 이미 사라진 줄은 `ok=false`다. 차단 버튼은 기존 `swipe(id)`를 쓴다. 화면에서 받기 성공 응답의 `state`를 반영하면 게이지가 즉시 갱신된다.

## UX 대개편의 코어 계약

### 받을 것 모음함

`snapshot().claimables`와 일반 액션 응답의 `state.claimables`는 같은 목록이다. 도전 중에는 빈 배열이다. `kind`는 `attendance`, `mission`, `book`, `growth`, `achievement`, `rookie`, `opening`, `ad`, `action` 중 하나다. 배지는 `bulkEligible: true`인 항목을 센다. 광고와 도전 열쇠는 목록에 보이며 배치 지급 대상에서 빠진다. 광고 면의 `requiresAd: false`는 패스 보상 지면이다. 이 경우에도 기존 `watchAd` 호출로 그 지면을 선택해 지급한다.

```json
{
  "claimables": [
    {"kind":"book","id":"10","label":"도감 10종 보상","bulkEligible":true,
     "reward":{"data":0,"pieces":1,"vouchers":0,"p":"0","pShort":"0","items":[]}},
    {"kind":"ad","id":"CreditBox","label":"데이터 상자","bulkEligible":false,"remaining":1,"requiresAd":true,
     "reward":{"data":15,"pieces":0,"vouchers":0,"p":"0","pShort":"0","items":[]}},
    {"kind":"action","id":"challenge","label":"일일 도전 열쇠","bulkEligible":false,"remaining":2,
     "reward":{"data":0,"pieces":0,"vouchers":0,"p":"0","pShort":"0","items":[]}}
  ],
  "openingRewardNextAt": 1700000050000
}
```

`claimAll()`의 `{ok, claimed, total, state}`에서 `claimed`는 실제 지급 행과 실제 지급량이고 `total`은 같은 보상 구조의 합계다. 일일 미션과 성장 미션이 데이터 원장을 공유하면 한 번만 지급한다. 먼저 지급한 P로 다음 항목의 1회 상한이 달라질 수 있어, 합계에는 실제 지급을 쓴다. 입력 인수와 광고 영수증을 받지 않는다. 수령한 보상은 재호출·저장 복원 뒤 목록에서 빠진다.

받은 내역 예시다. 응답의 `state`에는 보상 적용 뒤 전체 스냅샷이 함께 들어온다.

```json
{
  "ok": true,
  "claimed": [
    {"kind":"opening","id":"opening","label":"첫 10분 보상","bulkEligible":true,
     "reward":{"data":0,"pieces":2,"vouchers":0,"p":"0","pShort":"0","items":[]}}
  ],
  "total":{"data":0,"pieces":2,"vouchers":0,"p":"0","pShort":"0","items":[]}
}
```

`items[].id`는 표준 교환권 이름과 광고 효과용 `battery_cells`, `boost_minutes`, `overclock_minutes`, `upgrade_ranks`를 사용할 수 있다. 칭호 보상은 `reward.titles`에 들어간다. `opening` 항목은 `claimOpening()`이나 모두 받기로 적립된 조각을 받는다. `openingRewardNextAt`는 UTC 밀리초이며 필드가 있을 때까지 진행 판을 계속 새로고침할 필요는 없다. 해당 시각에 상태를 한 번 요청하면 다음 보상이 반영된다. 백그라운드에서 돌아오면 기존 상태 새로고침을 사용한다.

### 다음 행동과 강화 수치

```json
{
  "nextActions":[
    {"kind":"upgrade","id":"memo","n":3,"costP":"1740","costPShort":"1.74K",
     "gainPerMin":"2240","gainPerMinShort":"2.24K","gainPerMinPermille":120,"gainPct":12.0,"reason":"income_per_p"}
  ],
  "apps":[{"id":"memo","nextUpgrade":{"stage":4,"nextStage":5,"goalP":"620","goalPShort":"620",
    "gainPerMin":"800","gainPerMinShort":"800","deckPowerDelta":"270","deckPowerDeltaShort":"270","canBuy":true}}]
}
```

상태에는 실행 가능한 추천이 최대 세 개다. 구입은 `buy(app,equip=1)`과 같은 장착을 가정한다. 강화는 `n`이 없으면 한 단계, 있으면 묶음 전체의 가격과 이득이며 기존 `upgradeN(app,n)`로 실행한다. 가격이 있는 직접 성장 후보는 실제로 지불할 P당 덱의 예상 분당 증가량이 큰 순으로 정렬한다. 피버·환생·수령처럼 지금 실행할 무료 행동을 우선 표시한다. 카드·판 보조 기능은 슬롯과 구매 조건을 갖춘 경우에만 보조 추천으로 넣고, 직접 수입 예측값이 없는 경우 `gainPct: 0`이다. 각 `reason`은 화면의 문구 키 매핑에 쓴다.

`panel().apps[].nextUpgrade.gainPerMin`은 한 단계의 해당 앱 기준 P/분 증가량이다. `deckPowerDelta`는 현재 장착 덱의 전투력 변동이며, 미장착 앱은 0이다. 수치는 고정 기준 밀기량을 적용한 비교 견적이다. 실제 연쇄·판 확률과 기간제 효과의 실측 수입은 플레이에 따라 달라진다.

### 복귀 요약

기존 `offline()` 응답에 실제 정산 요약을 추가한다. `paid`/복귀 광고 필드는 기존 계약을 쓴다.

```json
{
  "returnSummary":{"earnedP":"12345","earnedPShort":"12.3K","autoClears":0,"batteryRecharged":8,
    "levelFrom":3,"levelTo":5,
    "expired":[{"id":"boost","endedAt":1700000040000}],
    "unlocked":[{"kind":"card","id":"Update","label":"업데이트"}]}
}
```

자동 정리는 v2에서 제거됐으므로 `autoClears`는 0이다. 충전 칸 수는 정산 전후 차이이며, `expired`에는 실제 부재 시간에 끝난 패스·배속 패스·부스트·오버클럭·피버·방해 금지 효과만 들어간다. `unlocked`는 이번 복귀 직전과 정산 뒤를 비교한 신규 기능이다.

## 비공개 테스트 계측 · 레벨업 · 미르 장면

기존 `beats`, `state`, `prestigeReceipt`를 유지한다. 최상위 `levelUp`은 본편의 한 응답에서 레벨이 실제로 오를 때만 있다. 시작 레벨과 최종 레벨 사이에서 열린 항목을 합치고, 열림 레벨·종류·ID 순서로 정렬한다. 출현 순서와 기존 `levelUp` 비트는 그대로 재생할 수 있다. 이 응답은 렌더링과 한 번의 레벨업 통계를 위한 것이다. 아래 예시에서는 해금 항목 두 개를 발췌했다.

```json
{
  "levelUp": {
    "from": 3, "to": 6, "source": "swipe",
    "unlocks": [
      {"id":"Update","kind":"card","icon":"card:Update","atLevel":4,
       "nameKey":"unlock_name_card_update","descKey":"unlock_desc_card_update"},
      {"id":"event_slot","kind":"feature","icon":"deck","atLevel":6,
       "nameKey":"unlock_name_feature_event_slot","descKey":"unlock_desc_feature_event_slot"}
    ],
    "rewards": []
  },
  "telemetryEvent":{"kind":"swipe","firstSwipe":true,"physical":3,"k":3,"waves":0,"end":"natural"}
}
```

- `kind`는 `app | pro | card | assist | feature`다. `icon`은 `app:<id>`, `card:<id>`, `assist:<id>` 또는 기존 기능 아이콘 이름이다. app과 PRO는 같은 앱 그림을 쓴다. 순서대로 내려오는 이름·설명 키는 [levelup-unlocks.json](levelup-unlocks.json)의 해당 `ko` / `en` 값을 locale에 넣어 쓴다. 슬롯 종류마다 한 카드에 합친다.
- `rewards`는 별도의 레벨 통과 보상 배열 `[{kind,amount}]`다. 현행 규칙에서 레벨 통과 자체에는 지급이 없어 빈 배열이다. 밀기·복귀·보상 수령으로 들어온 P는 계속 기존 정산 필드를 사용한다. UI에 빈 보상 상자를 띄우거나 정산 P를 레벨 보상으로 한 번 더 더하지 않는다.
- [계측 계약](closed-test-metrics.md#4-화면코어-필드)의 `telemetry`, `telemetryEvent`, `progressClass`와 [미르 장면 계약](miru-scene-triggers.md#1-화면-계약과-저장)의 `alliScenes`를 추가한다.

### 첫 보상 미수령 수와 비공개 빌드 이름

```json
{"claimables":[{"kind":"opening","id":"opening","progressClass":"timed","offerN":3,"reward":{"pieces":3}}]}
```

```json
{"version":"0.7.0","cohort":"closed-01"}
```

오프닝 보상을 보여 줄 때 `ct_reward_shown.offer_n`은 `claimables[].offerN`에서 읽는다. 모두 받기는 `claimed[].offerN`, 개별 받기는 `telemetryEvent.pieces`를 사용한다. 광고·도전의 `remaining`은 남은 사용 횟수다. 앱 호스트 `info().cohort`가 있으면 `ct_cohort`로 쓰고, 비어 있으면 필드가 생략되므로 버전의 `v` 접두사를 사용한다. [빌드 속성과 계측 규칙](closed-test-metrics.md#오프닝-보상과-빌드-이름)

### 타이틀 배경·미르 복장 자리

`snapshot().cosmeticLoadout`에 `title_bg`와 `alli_outfit`이 추가된다. 각 값은 장착 ID 또는 `null`이다. 기존 `theme`과 `backdrop`은 판의 꾸미기 목록으로 계속 사용한다.

```json
{"cosmeticLoadout":{"theme":"mint_shade","title_bg":null,"alli_outfit":"alli_outfit_raincoat"}}
```

기본 타이틀은 낮 화면이다. 예시 ID는 정식 판매 목록에 올리기 전까지 샘플 저장에서만 쓴다. [슬롯·가격 제안](cosmetic-expansion-slots.md)

### 미르 대화 표시 등급

`alliScenes[]`가 `tier`를 내보낸다. ID·대사 키·수령 기록은 같은 기준을 쓴다.

```json
{"alliScenes":[
  {"id":"alli_unlock_fever","key":"alli_unlock_fever","tier":"full"},
  {"id":"alli_unlock_deck","key":"alli_unlock_deck","tier":"sd","art":"g07"},
  {"id":"alli_unlock_pro","key":"alli_unlock_pro","tier":"merged","mergeInto":"level_up:unlocks"}
]}
```

전신만 기존 `vnQ`에 넣는다. SD는 같은 키의 한 줄과 `art` 스티커로 처리하고, 합침은 `mergeInto`의 기존 화면이나 장면을 사용한다. 기기에 보관된 이전 대기열도 전신 키만 남기도록 정리한다. [47개 분류와 회귀 표](miru-scene-triggers.md#4-표시-분류)

### 미르 온보딩 v3

화면 표시 이름 키 `alli_name`은 ko `미르`, en `Miru`다. 내부 키와 세이브 경로는 그대로 쓴다. 첫 성공은 `hint().id` 행을 안내하고, `swipe` 응답의 `ok`, `telemetryEvent.firstSwipe`, `beats` 및 기존 `levelUp`으로 확인한다. 첫 레벨업·해금 후속 안내에는 새 코어 필드가 필요 없다. 기존 `alli_tutorial_done`은 `{"key":"alli_tutorial_done","id":"alli_tutorial_done","tier":"merged","mergeInto":"ftue:handoff"}`로 전달된다. [대사 키·그림·강조 ID와 화면 조건](../design/mascot/onboarding-v3.md#1-대사와-강조-위치)

## 서버 Play 영수증 검증

`playEntitlement({})`는 로그인 직후와 복귀 때 호출한다. 결제창 전에 `billingAccountKey`를 Play obfuscated account ID에 넣는다. `verifyPlayPurchase({productId,purchaseToken})`는 신규 구매·복원에서 Play 토큰을 받았을 때 호출한다. `grant`는 일회성 상품 지급이고, `subscription`은 활성 패스다. `expiresAtMs`는 UTC 유닉스 밀리초다. 같은 지급 ID를 한 번만 적용한다. 일회성 상품 지급 저장 뒤에만 `finishPlayDelivery({productId,purchaseToken,claimId})`를 호출한다.

```json
{"ok":true,"state":"PURCHASED","grant":{"productId":"data_100","claimId":"play-order:example"},"subscription":null}
```

```json
{"ok":true,"subscription":{"productId":"pass_monthly","state":"CANCELED","expiresAtMs":1798761600000,"autoRenewing":false,"claimId":"play-order:example"},"subscriptionStatus":{"productId":"pass_monthly","state":"CANCELED","expiresAtMs":1798761600000,"autoRenewing":false},"billingAccountKey":"example","revokedOneTimeClaims":[]}
```

활성 패스가 없으면 `subscription:null`이다. 실패 응답 `{"ok":false,"reason":"account_mismatch"}` 또는 Firebase 일시 오류를 받을 수 있다. 일시 오류를 빈 구독으로 처리하면 안 된다. `revokedOneTimeClaims`는 같은 계정에서 회수된 일회성 지급 ID의 목록이다.

## L1 주간 도전 서버 재생

로그인 상태에서 순위 도전을 시작하기 직전에 `beginWeeklyL1({})`를 호출한다. 예시 응답은 `{"ok":true,"runId":"0123456789abcdef0123456789abcdef","utcDay":20801,"durationMs":60000}`이다. 받은 `utcDay`가 코어 도전일과 일치할 때만 순위에 제출한다. `challengeEnd()`의 신규 `rankMoves`에 성공한 밀기만 담긴다. `atMs`는 도전 시작 기준 밀리초다. 전용 밀기 한도는 요일 규칙의 `swipeLimit`을 쓰며 본편 배터리와 분리한다.

```json
{"runId":"0123456789abcdef0123456789abcdef","points":120,"titleId":"","moves":[{"rowId":2,"atMs":700}]}
```

위 모양으로 `submitWeeklyL1`을 호출한다. 서버는 실제 보드를 재생한 결과를 비교해 `{"accepted":true,"points":120}`을 돌려준다. 같은 ID의 기록은 두 번 반영하지 않는다. Firebase 일시 오류는 같은 ID로 재시도할 수 있다. 로컬 도전 또는 네트워크 없는 도전은 기존대로 플레이할 수 있으며 순위 기록에는 서버에서 발급한 ID가 있어야 한다.

## 세이브 이관·복구

로그인 후 자동 업로드 전에 `readCloudSave({})`로 최신 revision과 두 세대를 받는다. `save`와 `previous`는 원래 세이브 JSON 문자열 또는 null이다. 손상 여부를 검사할 때 `SaveCodec.recover`를 사용하고, 두 세대가 읽히지 않거나 새 버전인 경우 로컬 원본을 보존한다.

```json
{"revision":null,"save":null,"previous":null}
```

`writeCloudSave({save,expectedRevision})`는 이 기기의 변경을 저장할 때 사용한다. 새 계정은 `expectedRevision:null`이다. 응답 `{"ok":false,"reason":"conflict","revision":"newer-revision"}`이면 먼저 새 세이브를 내려받는다. 로컬 유지가 선택된 뒤에만 새 revision을 써서 재전송한다. 성공하면 `{"ok":true,"revision":"example-revision"}`이다. 호스트가 버전 2 쓰기를 시작할 때 `saveChecked()`를 사용한다.

## 원격 조정 적용 응답

기존 `applyTuning` 호출은 유지한다. 새 입력과 응답의 예시는 다음과 같다.

```json
{"version":2,"generation":7,"values":{"offlineMinimumMinutes":8}}
```

```json
{"ok":true,"generation":7}
```

`generation`은 전체 설정을 식별하는 단조 증가 정수다. 거부 시 `{"ok":false,"generation":7,"reason":"stale_generation"}`처럼 현재 사용 중인 순번을 돌려준다. 호스트의 다음 세션 캐시에는 성공한 JSON만 남긴다.

## 비공개 테스트 해금 레벨

기존 `levelUp.unlocks`와 `panel.apps`의 숫자만 바뀐다. `gallery`는 Lv13, `contacts`는 Lv20, `settings`와 `food`는 Lv22다. 기존 이름과 설명 키를 읽으면 된다.

```json
{"from":12,"to":13,"unlocks":[{"id":"gallery","kind":"app","icon":"app:gallery","atLevel":13,"nameKey":"unlock_name_app_gallery","descKey":"unlock_desc_app_gallery"}]}
```

## 본편 조작감 제안값

본편 최상위 `snapshot()`에 `feelParams`가 추가된다. 요청 없이 주기적으로 호출할 필요는 없다. 기존 도전 판에서는 필드가 생략되므로 랭크 도전의 조작·재생 박자는 기존 동작을 사용한다. 아래는 일부 필드 예시다.

```json
{"feelParams":{"version":1,"scope":"main","swipe":{"boardWidth":390,"distance":62,"flickDistance":26,"flickSpeed":0.55,"minHorizontalRatio":1.2,"firstBurstP95BudgetMs":200},"chain":{"replayBudgetMs":2800},"fever":{"startBannerMs":180},"payout":{"walletCountMs":460},"levelUp":{"miniHoldMs":1600},"reducedMotion":{"hitStopMs":0,"cameraDelayMs":0}}}
```

거리와 순간 속도는 390 단위 판 좌표와 판 좌표/㎳다. `*Ms`는 밀리초, `amplitudes`는 플랫폼 진동 세기 0–255다. `hitStops`와 `haptics`의 `from`은 실제 폭발 수다. `entryMs`와 큰 연쇄 진동은 등급을 처음 넘길 때 적용한다. 가로 방향 비율과 두 속도 기준은 기존 화면 보호 경로가 입력을 받지 않은 경우에만 검사한다. [전체 값과 기준](feel-params.md#3-화면-연결)

## 후반 성장 및 구매 견적

`panel().growth.active`와 `meta().growth.active`는 기존 타입이다. 첫 클라우드 동기화 후 최고 Lv94부터 활성화할 수 있다. 기존 달성 시점의 성장 알림을 사용한다. 배다른민족과 챗GTP의 본편 P 가격은 `panel().apps[].price`와 `priceShort`를 그대로 읽는다. 챗GTP의 `unlockLevel`은 124다.

```json
{"growth":{"active":true},"apps":[{"id":"food","unlockLevel":22,"price":"298080000"},{"id":"ai","unlockLevel":124}]}
```

일반 할인 전 P 견적의 예시다. 세일이나 현재 앱 효과가 적용되면 응답에 내려온 실제 가격을 쓴다.

## 첫 배터리 소진과 완충 예측

본편 `snapshot()`과 액션 응답 `state`에 `batteryRecovery`를 추가했다. `telemetryEvent.firstBatteryDepleted`는 성공한 본편 밀기가 최초로 배터리를 양수에서 0으로 만든 경우에만 true다. 밀기 상태를 저장하면 `firstDepletedAtMs`도 함께 남는다. 피버·무료 밀기와 도전 판 밀기는 소진 신호를 새로 만들지 않는다.

```json
{"energy":0,"energyCap":30,"chargeEveryMs":60000,"now":1800000000000,"batteryRecovery":{"firstDepletedAtMs":1800000000000,"nextCellAtMs":1800000030000,"fullAtMs":1800001770000,"canSwipeNow":false}}
```

시각은 UTC 유닉스 밀리초다. 첫 소진 전에는 `firstDepletedAtMs:null`이며 완충 상태에서는 `nextCellAtMs`와 `fullAtMs`가 null이다. 도전 중 응답에는 `batteryRecovery`가 생략된다. 화면은 `chargeEveryMs`를 충전 안내에 쓰고, `canSwipeNow`가 true라면 첫 소진 안내를 미룬다. 기존 필드는 유지한다.

네이티브에서 버튼을 처리할 때 `WebSession.mainBatteryStatus(now)`가 현재 본편을 읽는다. 백그라운드에서는 같은 코어의 `Engine.batteryStatus(savedState, now)`로 저장본의 충전을 재계산할 수 있다. 두 메서드는 지급과 저장을 호출하지 않는다. [화면과 호스트 연결](../design/mascot/battery-return-onboarding.md#3-화면호스트-인계와-검수)

## 미루 이름 이관과 알림 연결

- 장면 배열 `miruScenes`의 요소는 기존 `key`, `id`, `tier`와 선택 `detail`·`art`·`mergeInto`를 유지한다. 저장은 `miruSceneHistory`, 복장 슬롯은 `cosmeticLoadout.miru_outfit`, 복장 ID는 `miru_outfit_*`로 읽는다. 구 응답·세이브는 경계에서 변환한다. 혼용 기간 클라우드 저장은 구 이름으로 투영하고 새 앱의 로컬 저장은 새 이름을 쓴다.
- 예시 `{"miruScenes":[{"key":"miru_unlock_deck","id":"miru_unlock_deck","tier":"sd","art":"g07"}],"cosmeticLoadout":{"miru_outfit":"miru_outfit_raincoat"}}`
- `window.Game.requestMiruReminder(id, kind)` 이후 `window.onMiruReminder(id, result)`로 호출을 일치시킨다. 종류는 `energy`, `gift`, `return`이며 결과는 `granted`, `denied`, `unavailable`이다. `miruReminderOptions()` JSON은 `permitted`와 각 종류 불리언을 반환한다. 알림에서 열 때 `takeMiruReminderDestination()`이 그 종류를 한 번 반환한다.

## 두 수 연쇄 힌트

`snapshot()`과 행동 응답의 `state`에 선택 필드 `chainSetup`을 추가했다. 예시는 스와이프 8회가 끝난 판에서, 21·24번 알림 사이의 23번 줄을 먼저 밀면 22번 줄이 연쇄를 여는 경우다.

```json
{
  "swipes": 8,
  "chainSetup": {
    "atSwipe": 8,
    "firstId": 23,
    "nextId": 22,
    "matchIds": [21, 24]
  }
}
```

- `atSwipe`는 제안이 속한 회차의 스와이프 횟수다. 세 ID 필드는 모두 `rows[].id`와 같은 행 식별자이며 `matchIds`는 위·아래 순이다.
- 제안에는 현재 판에 있는 네 줄만 쓴다. 첫 수 후 랜덤 보충과 무관하게, 다른 행동 없이 `nextId`를 밀면 `matchIds`가 합쳐져 물리 폭발이 한 번 이상 난다. 보충으로 이어지는 추가 폭발이나 점수량은 확정하지 않는다. 즉시 합칠 수 있는 줄이 있거나, 남은 일반 밀기가 두 번 미만이거나, 일일 도전이면 필드가 없다.
- 아래 `chainReading`을 사용하면 코어가 무폭발 연속 횟수와 첫 수 이후에 남은 알림을 추적한다. 기존 `hint().id`, `chainSetup` 계약도 쓸 수 있다.

### 판 읽기 단계

`snapshot()`의 최상위와 행동 응답의 `state`에 선택 필드 `chainReading`이 들어간다. 본편에서 성공한 앱·스팸·와일드 밀기 두 번이 물리 폭발 없이 끝나고, 현재 판에 가능한 두 수가 있을 때 `first`가 온다. 이벤트·전화만 처리한 입력은 횟수를 추가하지 않는다. 하나의 무폭발 구간에서 기회는 한 번이다. `run`은 누적 초기화·동기화 횟수로 만든 문자열이고 `atSwipe`는 이 회차의 밀기 횟수다.

```json
{"chainReading":{"phase":"first","run":"0:0","atSwipe":8,"firstId":23,"matchIds":[21,24]}}
```

추천한 첫 수를 실행한 뒤 원래의 두 앱이 가운데 줄을 사이에 두고 실제로 남아 있으면 다음과 같이 응답한다.

```json
{
  "state":{"chainReading":{"phase":"prepared","run":"0:0","atSwipe":9,"matchIds":[21,24]}},
  "chainReadingResult":{"kind":"prepared","matchIds":[21,24]}
}
```

`prepared`에서는 두 앱만 강조한다. 플레이어가 사이의 줄을 골라 두 앱이 실제로 합쳐져 폭발하면 해당 밀기 응답 최상위에 `{"chainReadingResult":{"kind":"completed","matchIds":[21,24]}}`이 붙는다. 정상 밀기에서 다른 줄을 고르면 준비 상태는 끝난다. 자리 교환과 세션 재생성도 단서를 지운다.

화면은 온보딩과 시트가 끝난 상태에서만 단서를 표시하고, 표시 중인 판이나 덱이 바뀌면 지운다. 실제로 단서를 표시한 횟수와 이어서 성공한 횟수를 비교한다. `chainReadingResult` 자체에는 화면이 단서를 실제로 표시했는지에 관한 정보가 없다.

## 방전 뒤 구매 목표 복귀

본편에서 마지막 배터리를 실제로 쓰면 그 밀기 직전에 상점 첫 줄로 보였던 열린 앱을 회차 목표로 저장한다. 목표를 이미 저장했다면 그대로 이어간다. 가이드·보너스·피버의 무료 밀기와 일일 도전은 방전으로 세지 않는다. 저장에는 선택 필드 `state.batteryGoalApp` 하나만 들어간다. 옛 저장에는 기본값이 적용되고, 해당 앱을 구매하거나 본편을 초기화·동기화하면 지워진다.

`snapshot().batteryRecovery.goal`과 행동 응답 `state.batteryRecovery.goal`에 같은 형식이 온다. `offline()`의 `state`에도 들어가며, 정산·충전이 적용된 지갑을 기준으로 계산한다. 짧게 돌아와 오프라인 정산을 호출하지 않았다면 전경 스냅샷으로 읽는다.

```json
{
  "goal": {
    "appId": "flash",
    "canBuy": true,
    "priceP": "90",
    "pricePShort": "90",
    "remainingP": "0",
    "remainingPShort": "0",
    "progressPermille": 1000,
    "nextAction": {
      "kind": "buy",
      "id": "flash",
      "reason": "goal_ready",
      "costP": "90",
      "costPShort": "90",
      "gainPerMin": "0",
      "gainPerMinShort": "0",
      "gainPerMinPermille": 0,
      "gainPct": 0.0
    }
  }
}
```

- P는 정확한 십진 문자열이고 표시에는 `Short`를 쓴다. 진행도는 0~1,000이다. 구매 가능 여부는 `canBuy`를 쓴다. 예시의 가격은 형식 설명용이다.
- `nextAction`은 구매 가능 시 `buy`, 수령할 P가 있으면 `claim`/ `claimAll`, 지급 속도 추정상 목표에 더 빨리 도달하는 장착 앱 한 단계가 있으면 `upgrade`, 밀 수 있으면 `play`/ `board`다. 표시할 행동이 없는 방전 상태에서는 기존 충전 시간만 보여 준다. 코어는 행동을 대신 실행하지 않는다. `gainPerMin`은 강화에서만 추정하며, 구매·수령·밀기의 0은 미산정이다.
- 화면과 호스트 연결 요청. 방전 카드에서 목표 앱을 직접 고르면 `api('setBatteryGoal', {app: 'flash'})`, 기억을 취소하려면 `{app: null}`로 제안한다. 호스트는 `WebSession.setBatteryGoal(appId, now)`로 전달하고 성공 응답은 기존 저장 호출로 확정한다. 응답은 `{ok, state}`이며 실패에는 `reason`이 추가된다. `challenge_active`, `can_swipe`, `unavailable_app`은 각각 도전 중·밀 수 있음·후보가 될 수 없는 앱이다. 취소는 도전을 제외한 본편에서 언제든 가능하다.
- 돌아오면 저장한 앱을 상점의 대상 줄로 연결한다. 한 복귀에 한 번만 안내하고, 목표가 없으면 현재 상점 목표를 사용한다. 푸시 권한이나 발송은 이 흐름과 별개다.

### 복귀 목표와 실제 판의 한 수

마지막 배터리로 처음 해금한 앱도 목표가 될 수 있다. 현재 상점에 남은 앱이 없으면, 지금 회차에서 레벨을 올려 열 수 있는 가장 가까운 앱을 기억한다. 환생 요구가 남은 앱은 이 후보에서 빠진다. 기존 `batteryRecovery.goal`에는 잠긴 목표에서만 `unlock`이 붙는다. `unlock.level`은 해금 레벨, `unlock.remainingRunP`와 `remainingRunPShort`는 레벨까지 부족한 회차 누적 P다. 기존 `remainingP`와 `progressPermille`는 지갑 기준이다. 저장 형식은 이전과 같은 `batteryGoalApp`을 쓴다.

배터리 0칸에서 충전된 뒤 `offline()`으로 돌아오면 루트에 `resumeGoal`을 더한다. 짧은 복귀나 복귀 카드 다시 열기는 `resumeBatteryGoal()`에서 `{ok, goal}`을 읽는다. `goal`과 `resumeGoal`은 같은 모양이다. 보유한 앱·초기화로 없어진 목표·일일 도전에서는 견적을 주지 않는다. `state.nextActions`에서도 저장한 앱의 구매나 목표를 당기는 강화는 일반 쇼핑·수령 후보 앞에 온다. 피버·환생의 기존 우선순위는 유지한다.

```json
{
  "ok": true,
  "goal": {
    "appId": "flash", "canBuy": false, "remainingP": "9", "remainingPShort": "9",
    "unlock": {"level": 2, "remainingRunP": "5", "remainingRunPShort": "5"},
    "nextAction": {"kind": "play", "id": "board", "reason": "goal_one_swipe"},
    "move": {"kind": "purchase_in_one", "rowId": 24, "run": "0:0", "atSwipe": 72,
      "walletAfterP": "218", "walletAfterPShort": "218"}
  }
}
```

- `purchase_in_one`은 현재 판·시간의 실제 스와이프 정산을 재생해 같은 앱을 구매할 수 있었을 때만 준다. `walletAfterP`는 견적이다. 보드·회차가 바뀌거나 다른 행동을 했을 때 강조를 지운다. 실제 밀기 뒤 새 `state`의 `goal.canBuy`를 다시 확인한 다음 앱 구매로 연결한다.
- `burst`는 해당 줄을 밀어 기존 두 행이 즉시 폭발하는 경우다. 기존 추천 줄보다 지갑 또는 회차 P가 줄어드는 수는 제외한다. `setup`은 두 수로 폭발을 준비할 수 있는 선택 단서다. 두 경우 `matchIds`는 원래 판의 두 행이며 제시할 조작은 `rowId` 하나다. `setup`의 두 번째 수는 플레이어가 판에서 고른다. 둘 다 P 예상 금액이나 추가 낙하 폭발을 약속하지 않는다. `move`를 생략한 `play`는 일반 판으로 돌아가는 경로다.
- 플레이어는 기존 `swipe`, `buy`, `upgradeN`, `claimAll`을 실제로 수행한다. 추천 조회 자체로 밀기나 구매는 발생하지 않는다. 먼저 받아야 상점 목표가 열리는 P 보상이 있으면 기존 `claim` 경로를 쓴다.
- JVM 개발 서버는 `/api/resumeBatteryGoal`과 `/api/setBatteryGoal?app=flash`를 제공한다. `app` 없이 호출하면 저장한 목표를 취소한다. 호스트는 이 두 호출을 기존 `WebSession`에 전달한다. 선택 저장·화면 연결 사양은 [개발 보고 §3](battery-return-play.md#3-화면-세션-인계)를 참고한다.

### 통합 검수용 복귀 판

Android에서 `Game.call("resumeBatteryGoal", "{}")`은 조회만 한다. 지급이 예정돼 있거나 아직 화면이 받지 않은 경우 `{ok:false}`를 보내고 `takeOffline()`이 정산 후의 `resumeGoal`을 포함한 전체 응답을 한 번 전달한다. `Game.call("setBatteryGoal", "{}")` 또는 `{"app":null}`은 목표를 지우며, 목표 변경을 기존 저장 경로로 반영한다.

아래 주소는 **로컬 JVM 개발 서버**에서 시드 5의 전용 테스트 판을 연다. 판마다 먼저 주소를 호출하고 게임 화면을 열거나 새로고침한다. 현재 판의 `GET /api/resumeBatteryGoal`로 응답을 확인하고 짧은 복귀로 화면 동작을 확인한다. 브라우저에서 이미 목표가 표시됐으면 다음 시나리오 전 페이지를 새로고침한다.

| `GET /api/batteryReturnFixture?kind=…` | 기대 응답 | 검사할 입력 |
|---|---|---|
| `locked` | 음악, `unlock.level:12`, 지갑 기준 부족 P 0, `canBuy:false` | 방전 카드에서 음악을 누르면 잠긴 앱 줄을 보여 준다. |
| `purchase_in_one` | 손전등, `move.rowId:22` | 22번 줄을 밀면 구매 가능 상태가 된다. |
| `burst` | 회의 앱, `move.rowId:21`, `matchIds:[20,22]` | 21번 줄을 밀면 두 앱이 폭발한다. |
| `setup` | 회의 앱, `move.rowId:22`, `matchIds:[20,23]` | 22번 줄을 먼저 밀면 다음에 붙일 수 있는 두 앱이 남는다. |

정산 자체를 검사할 때는 `locked`의 응답 시각 `now`에 900000을 더해 `/api/offline?ms=900000&now=<시각>`을 부른다. 정산 뒤 `resumeGoal.appId`는 저장한 목표와 같아야 한다. 테스트 판 설정은 실제 게임의 브리지에 연결되지 않는다.

## 데이터 단품 첫 충전 두 배

`bm()`의 `packs[].data`는 일반 지급량, `packs[].gets`는 현재 자격이 적용된 실제 지급량이다. `firstData`가 참이면 모든 단품의 `gets`가 정확히 `data × 2`다. 항목 `firstTopUpMultiplier: 2`를 추가했다. 구형 배너에서 쓰는 `firstBonusCap`은 기존 숫자 필드로 제공하며, 현재 상품 중 가장 큰 보너스 16,800개를 나타낸다. 개별 상품의 지급 계산은 이 값으로 자르지 않는다.

```json
{"firstData":true,"firstTopUpMultiplier":2,"firstBonusCap":16800,"packs":[{"id":"data_3700","data":3700,"gets":7400,"won":33000}]}
```

화면 세션 요청. 첫 충전 문구는 “데이터 단품 아무거나 첫 1회 두 배”로 두고, 카드 지급량에는 `gets`를 사용한다. 구형 배너의 최대 수치 표시는 판매 중인 팩 중 최대 보너스를 뜻한다. ₩12,000 추천 태그를 남기면 입문용 추천으로 표현한다. 첫 충전의 원당 데이터 최고값은 현행 가격표에서 ₩119,000 팩이다. [상품 효율표](../bible/17-value-standard.md#3-현행-상품의-같은-잣대-비교)

## 비공개 시험 변이 체험

`RuleSet.mutationTrialPilot=true`로 만든 본편 코어 세션의 `snapshot()`, `swipe()` 및 `act()` 내 `state`에 `mutationTrial`이 추가된다. 모든 활성 조건을 만족한 후보가 있거나 저장한 체험 이력이 있을 때 보인다. 기본 `RuleSet.live()`와 별도 도전에서는 이 필드가 생략된다.

```json
{"mutationTrial":{"status":"available","limit":30,"offers":[{"app":"game_blocks","category":"Media","categorySynergyChanges":[{"app":"ott","beforePct":30,"afterPct":65}]}]}}
```

`categorySynergyChanges`는 지금 장착한 덱에서 변화가 있는 앱만 담는다. `beforePct`·`afterPct`는 해당 앱에 적용되는 기능 카테고리 시너지의 전후 보너스 %이며, 덱 전체 수입 상승률로 쓰지 않는다. 예시 수치는 덱에 따라 달라진다.

사용자가 제안을 선택할 때 화면 호출은 `api('startMutationTrial', {app: 'game_blocks'})`이고 코어 호출은 `WebSession.startMutationTrial(appId, now)`이다. JVM 개발 서버에서 `GET /api/startMutationTrial?app=game_blocks`로 연결된다. Android 호스트 연결 시 기존 `act`와 같이 `{ok,state}`를 받고 성공 때 기존 저장 경로를 사용한다. 코어는 기존 `telemetryEvent` 형식으로 `mutation_trial_started`를 성공 응답에 넣는다.

```json
{"ok":true,"state":{"mutationTrial":{"status":"active","limit":30,"app":"game_blocks","remaining":30,"offers":[]}}}
```

| 값 | 의미 |
|---|---|
| `available` | 제안 목록에서 한 개를 고를 수 있음 |
| `active` | 해당 앱이 장착된 본편에서 효과 적용, `remaining` 단위는 앞으로 성공할 밀기 횟수 |
| `paused` | 해당 앱을 덱에서 빼거나 적용 자격을 잃어, 효과와 횟수 차감을 멈춤 |
| `completed` | 30회 소진, `remaining: 0` |
| `expired` | 초기화·동기화로 종료. 남은 숫자는 종료 당시 기록 |

시작 조건은 유효 동기화 2회, 지정 앱 ★5·보유·장착 및 별도 기존 연구 체험 미적용이다. 성공한 본편 밀기만 차감한다. 무효 밀기·대상 탐색·도전·복귀로 횟수가 바뀌지 않는다. 계정 저장에 결제 없는 체험 기록 하나를 남겨 재시작·재요청에서 새로 지급하지 않는다. 실제 화면·Android 연결과 기기 간 오래된 클라우드 저장 재적용은 통합 검수에 남아 있다. [시뮬과 비공개 시험 판정 §3](deck-scope-release-report.md#3-다음-단계의-비공개-시험-인계-준비)

### JVM 로컬 재현

저장소 루트에서 실행한다. 예제는 노블록스 체험용이고 포크몬 고는 파일·앱 ID를 `game_monster`로 바꾼다.

```sh
./gradlew -p core installDist
trial_dir=$(mktemp -d)
core/build/install/notification-cleaner-core/bin/notification-cleaner-core serve 8765 \
  app/src/main/assets/game docs/balance/deck-scope-release-data/mutation-fixtures/game_blocks.json \
  --mutation-trial --save-to="$trial_dir/state.json"
```

```sh
curl -fsS http://127.0.0.1:8765/api/snapshot
curl -fsS 'http://127.0.0.1:8765/api/startMutationTrial?app=game_blocks'
# Send an id from state.rows to /api/swipe?id=ID.
```

같은 경로로 다시 실행하면 출력 저장이 초기 예제보다 우선한다. 파일은 정적 파일 폴더 밖에 두며 부모 디렉터리는 실제로 있어야 한다. 파일 교체에는 같은 디렉터리에서 원자적 이름 변경을 지원하는 로컬 파일시스템이 필요하다. `--mutation-trial` 없이 실행하면 기본 규칙이 적용된다.

## 환생 별·변이 교환권 파일럿

`RuleSet.prestigeExchangePilot`을 켠 본편에서 `snapshot().prestigeExchange`와 액션 응답의 같은 `state` 필드를 읽는다. `generation`은 이번 회차에 해당하는 저장된 정수다. `resetReleaseLimit`·`syncReleaseLimit`은 지금 회수 가능한 건수다. 각 `targets`는 이번 회차에서 배정할 수 있는 앱 ID 목록이다. 앱 구매와 덱 장착은 기존 경로를 따른다. `mutation.app: null`은 보관 중이라는 뜻이다.

```json
{
  "prestigeExchange": {
    "generation": 1,
    "resetReleaseLimit": 0,
    "syncReleaseLimit": 0,
    "assignedStars": [],
    "starVouchers": [{"id":"star-1","tier":8,"stars":5,"targets":["dance"]}],
    "researchCostData": 2000,
    "researchOffers": []
  }
}
```

| 시점 | 브리지 호출 제안 | 코어 |
|---|---|---|
| 배정 유지 후 환생 | 기존 `reset` / `sync` | `reset(now)` / `sync(now)` |
| 선택 편집 후 환생 | `reset` / `sync`에 `{exchange:{generation:0,stars:["game_blocks"],mutation:false}}` | `reset(now, exchange)` / `sync(now, exchange)` |
| 별 교환권 사용 | `assignPrestigeStar`에 `{generation:1,id:"star-1",app:"dance"}` | `assignPrestigeStar(generation, id, appId, now)` |
| 변이 교환권 사용 | `assignPrestigeMutation`에 `{generation:1,grade:1,app:"game_monster"}` | `assignPrestigeMutation(generation, grade, appId, now)` |
| 연구 확정 | `researchMutation`에 `{app:"game_blocks"}` | `researchMutation(appId, now)` |

요청은 `{ok,state}`를 반환한다. 새로운 지급·배정은 `ok:true`가 나왔을 때만 표시한다. 실패 후에는 응답의 교환 가능 목록과 세대 번호를 새로 읽는다. 별 창에서 이미 별이 있는 앱은 배정 대상에 없다. 연구 대상 목록은 진입·보유 조건을 뜻하고, 비용 확인은 현재 데이터 잔액으로 표시한다.

JVM 개발 서버 위 실행 예에서 `--mutation-trial`을 `--prestige-exchange`로 바꾸고 출력 저장에 새 경로를 준다. 노블록스 예제에서 `/api/reset?generation=0&stars=game_blocks`로 회수하고 `/api/assignPrestigeStar?generation=1&id=star-1&app=dance`로 적용할 수 있다. `sync`도 같은 쿼리 모양이고, 여러 별 묶음은 쉼표로 구분하며 변이 회수는 `mutation=1`이다. Android는 위 JSON 호출 제안을 쓴다. [설계와 적용 범위 §1·§4](prestige-deck-exchange.md)

## 회차 덱 강화 파일럿

`RuleSet.deckUpgradePilot`을 켜고 파일을 실제로 받은 초기화를 한 번 넘긴 본편에서 `snapshot().deckUpgrades`가 나타난다. 액션 응답은 같은 값을 `state.deckUpgrades`로 내린다. `lines`는 현재 영향을 받는 줄과 이 회차에 이미 구매한 줄이다. 구성원을 뺀 줄은 `active:false`인 채 단계가 남는다.

```json
{
  "deckUpgrades": {
    "run": "1:0",
    "goalApp": "beat",
    "lines": [{
      "id": "synergy:Media",
      "rank": 9,
      "active": true,
      "unlockLevel": 20,
      "ranksToStep": 1,
      "members": ["ott", "dance"],
      "next": {"count":1,"costP":"4200","costPShort":"4.2K","affordable":true,"gainPerMin":"1000","gainPerMinShort":"1K","gainBasisPoints":52},
      "step": {"count":1,"costP":"4200","costPShort":"4.2K","affordable":true,"gainPerMin":"1000","gainPerMinShort":"1K","gainBasisPoints":52}
    }]
  }
}
```

- `id`는 `all`, `region:<권역 id>`, `synergy:<카테고리 이름>`이다. `next`는 1단계, `step`은 다음 10단계까지의 전체 구간이다. 잠겼거나 효과를 받는 덱이 아니면 두 견적이 생략된다.
- `gainPerMin`은 같은 덱의 직접 정리 기준 P/분 견적이다. `gainBasisPoints:52`는 그 견적 대비 +0.52%다. 실제 플레이에서 얻는 P/분이나 다음 구매까지의 실제 시간은 아니다.
- 구매 호출 제안은 `buyDeckUpgrade({id,rank,n,run})`이다. `rank`와 `run`은 구매 직전 스냅샷에서 읽는다. `n`은 선택한 견적의 `count`다. 잔액·장착 조건·회차·단계 중 하나라도 달라져 구매가 불가능해지면 `ok:false`이며, 다시 조회한 견적을 사용한다. 일괄 구매 가격은 단계별 금액의 정수 합계다.
- 추천에 범위 강화가 선택되면 `nextActions` 또는 `batteryRecovery.goal.nextAction`에서 `kind:"deckUpgrade"`와 해당 `id`가 온다. `n`이 생략되면 1이다. 목표 앱을 살 수 있다면 `kind:"buy"`를 우선한다. 확정 보상과 환생·피버의 기존 안내는 상위 우선순위에 남는다.

JVM 개발 서버 실행 명령에 `--deck-upgrades`를 추가한다. 구매 요청 예는 `GET /api/buyDeckUpgrade?id=synergy%3AMedia&rank=9&n=1&run=1%3A0`이다. 두 단계 환생 모두 새 회차에서 범위 강화를 비운다. [구매 설계와 판정 §1–4](deck-upgrade-purchase-design.md)

## 후기 복구 의뢰 파일럿

JVM의 `--recovery-jobs`로 켠 본편에서 `snapshot().recoveryJob`과 액션 응답의 `state.recoveryJob`을 사용한다. 최초 제안은 후기 판에서 기존 초기화 신호가 뜨고, 유효 동기화 이후 아직 레벨로 열 수 있는 앱이 남았을 때 나타난다.

```json
{"recoveryJob":{"run":"30:6","status":"offered","targetApp":"ott","choices":["mixed"],"requiredBursts":3,"requiredCategories":2,"requiredFeverApps":3}}
```

- 시작 호출 제안은 `startRecoveryJob({kind,run})`이다. JVM에서는 `GET /api/startRecoveryJob?kind=mixed&run=30%3A6`로 호출한다. `run`은 현재 응답 그대로 사용한다. 코어가 같은 회차에 선택한 의뢰를 저장하며, 이전 회차·중복 시작은 `ok:false`다.
- `active`의 `kind`가 `mixed`면 물리 폭발 `bursts`와 실제 기능 종류 수 `categories`를 표시한다. `fever`면 같은 피버에 터뜨린 서로 다른 앱 수 `feverApps`를 표시한다. 두 번째 피버의 진행은 새로 센다.
- 완료한 밀기에 지급 여유가 0이면 `awaiting_payout`이 되며 다음 본편 밀기에서 지급 여유를 다시 계산한다. 지급 때 `completed`와 `paidP/paidPShort`가 들어오고, 해당 스와이프 응답에 `recoveryPaidP/recoveryPaidPShort`가 한 번 나타난다. `earned`는 일반 밀기 보상이며 계좌에 들어간 합계는 `walletPaid`를 사용한다. 의뢰 지급은 최고 기록과 광고 배수 기준에서 제외한다.
- `targetApp`은 의뢰가 나타났을 때 보인 다음 레벨 해금 목표다. 앱 해금·구매는 기존 경로 그대로다. 초기화나 동기화로 회차를 끝내면 회차의 의뢰 상태가 정리된다. 한 유효 동기화 주기에 지급은 1회다.

[의뢰 정책과 재생 §2–5](recovery-jobs.md)

## 알림 자리 교환과 스팸 차단 파일럿

JVM 개발 서버의 `--board-tools`를 켜면 본편의 `snapshot().boardTools`와 액션 응답의 `state.boardTools`를 사용한다.

```json
{
  "boardTools": {
    "run": "30:6",
    "swapUnlocked": true,
    "swapCharge": 1,
    "swapPairs": [{"first":102,"second":103,"burstContacts":2}],
    "spamShieldAvailable": true,
    "spamShieldLeftMs": 0,
    "spamShieldDurationMs": 180000,
    "fallSpamScalePermille": 700
  }
}
```

- 복구 의뢰 응답에서 `rewardKind:"notification_swap"`는 자리 교환 해금과 사용권을 뜻한다. 성공 시 해당 밀기에 `recoverySwapGranted:true`가 오고 의뢰 상태의 `swapGranted`가 저장된다. 권리가 있으면 `swapPairs`에 지금 판에서 바로 폭발을 만들 수 있는 인접 알림 쌍을 낸다. `burstContacts`는 교환 직후 기준으로 폭발 가능한 접점 개수이며, 낙하를 포함한 실제 연쇄 길이는 응답 비트로 재생한다.
- 호출 제안은 `swapNotifications({first,second,run})`이다. JVM은 `GET /api/swapNotifications?first=102&second=103&run=30%3A6`을 쓴다. 수락 후 첫 비트 `{"t":"swapped","upperId":102,"lowerId":103}`의 ID는 바꾸기 전의 위·아래 순서다. 교환 이후의 `merged`, `burst`, `spawn`, `chainEnd`와 최종 행 동기화는 기존 플레이 경로를 그대로 쓴다.
- `startSpamShield()`는 교환 해금 뒤에 나오는 3분 차단 체험을 켠다. 새 스팸 발생·복제를 정지하고, 이미 이어진 콤보의 접점을 막는 스팸은 `{"t":"spamBlocked","id":104}`로 지운다. 이 비트는 해당 행 제거만 뜻한다. 과부하 상한과 전화·이벤트 처리 규칙은 기존 정산을 따른다.
- `fallSpamScalePermille`는 낙하 중 스팸 확률에 곱하는 값이다. 합산된 방해 확률이나 실제 종료율은 아니다. 차단 시간은 밀리초이며 앱을 벗어난 시간도 포함한다.

`--board-tools`는 세 기능을 함께 켠다. 개발 서버에서는 `--notification-swap`, `--spam-filter-steps`, `--spam-shield`를 따로 켤 수도 있다. `boardTools.swapEnabled`와 `spamShieldEnabled`를 각각 확인한다. 필터 계단을 켜면 30단계 전까지 `nextFilterStep:{rank,scalePermille}`로 다음 계단을 내려준다.

차단만 켠 경우 복구 의뢰의 `rewardKind`는 `"spam_shield"`이며 완료한 응답에 `recoveryShieldGranted:true`가 온다. 먼저 완료한 복구 의뢰가 저장된 계정도 차단을 사용할 수 있다. 새 의뢰는 수락 당시의 보상 종류를 저장한다. `spamShieldMoveEstimate`는 현재 배터리와 무료 밀기, 발동 가능하거나 켜진 피버 시간 3초당 한 번을 합한 추정치다. `spamShieldHasMoves`는 그 합이 6회 이상이며 사용 시점 안내에 쓴다. 실제 사용 가능 여부는 `spamShieldAvailable`이 결정한다.

## 후기 연쇄 목표 파일럿

`RuleSet.lateChainGoalMoves > 0`일 때 자격을 만족한 본편 `snapshot()`과 `swipe().state`에 `lateChainGoal`이 나타난다. `app`은 목표 앱 ID, `nextLevel`은 현재 목표가 완료될 때 도달할 레벨, `appUnlockLevel`은 그 앱이 실제 열리는 레벨이다. 횟수의 단위는 스와이프이며, 한 번의 스와이프에서 `requiredPhysicalBursts` 이상의 실제 폭발이 필요하다. `quotedP`는 첫 유효 스와이프의 견적을 저장한 최대 지급액이다. 첫 유효 입력 전에는 현재 견적을 표시하며, `remainingP`는 지금 다음 레벨까지 부족한 P다.

```json
{
  "lateChainGoal": {
    "app": "secret",
    "nextLevel": 92,
    "appUnlockLevel": 92,
    "qualifyingMoves": 8,
    "requiredMoves": 24,
    "requiredPhysicalBursts": 3,
    "quotedP": "15000",
    "quotedPShort": "15K",
    "remainingP": "12000",
    "remainingPShort": "12K"
  }
}
```

목표가 정산된 `swipe()`의 최상위 필드에는 `lateChainPaidP`·`lateChainPaidPShort`가 추가되고, `walletPaid`·`walletPaidShort`에는 목표 지급까지 포함된다. `earned`는 일반 지급 그대로다. 기존 `levelUp`과 해금 카드가 이 레벨 상승에도 적용된다. 별도 수령 API는 없으며 저장에는 선택 필드 `lateChainGoal`이 남는다. 성장판에서는 켜져 있다(맨 위 12/24 항목).

```json
{
  "earned": "120",
  "lateChainPaidP": "12000",
  "lateChainPaidPShort": "12K",
  "walletPaid": "12120",
  "walletPaidShort": "12.1K"
}
```

## 실제 환생 지급 견적

본편 `snapshot().prestigePayout`과 이를 포함하는 `panel().state.prestigePayout`에 지금 환생했을 때 지갑에 들어갈 양을 추가한다. `files`는 사용 중인 백업 부스트와 패스를 반영한 공장 초기화 파일이고, `gb`는 패스 배율을 반영한 사용 가능 GB다. 각 값과 짧은 표기는 문자열이다. 잠긴 행동은 0이며, 도전판에서는 객체를 생략한다.

```json
{
  "prestigePayout": {
    "files": "3500",
    "filesShort": "3.5K",
    "gb": "1400",
    "gbShort": "1.4K"
  }
}
```

화면의 “받을 양” 표시에서 `prestigePayout.files`·`gb`와 대응하는 짧은 표기를 읽는다. 예전 클라이언트에서는 기존 기본 견적을 쓸 수 있다. 기존 `backupFilesNowExact`, `gbNowExact`, `panel().prestige.filesNow`·`gbNow`와 활성화 조건은 그대로다. 새 금액은 누적 GB 기록이나 정산 조건에 쓰지 않는다.

## 후기 성장 통합 후보

`RuleSet.lateProgressionPilot`을 켠 본편에 한한다. 기존 `lateChainGoal`에 `targetLevel`을 추가한다. 이 값은 목표 앱의 실제 해금 레벨이다. `appUnlockLevel`은 기존 의미를 유지하며 `nextLevel`은 현재 판의 다음 레벨이다. 이 모드의 `quotedP`·`remainingP`는 `targetLevel`까지의 값을 표시한다. 8·16·24회 때도 기존 `lateChainPaidP`와 레벨업 비트로 지급을 통지한다.

마지막 앱 구매 이후에는 새 목표 카운터 대신 `swipe()`에 실제 추가 지급이 있을 때 `frontierChainPaidP`·`frontierChainPaidPShort`를 내보낸다. `walletPaid`에는 이 금액이 포함되고 `earned`는 기존 스와이프 지급을 나타낸다.

```json
{
  "lateChainGoal": {
    "app": "photo",
    "targetLevel": 108,
    "appUnlockLevel": 108,
    "nextLevel": 103,
    "qualifyingMoves": 7,
    "requiredMoves": 24,
    "requiredPhysicalBursts": 3
  }
}
```

```json
{"earned":"3000","frontierChainPaidP":"4500","frontierChainPaidPShort":"4.5K","walletPaid":"7500"}
```

## 후기 구매 비용 연쇄 목표 파일럿

`RuleSet.latePurchaseGoalMoves`가 양수인 v3 본편에서만 `snapshot().latePurchaseGoal`과 `swipe().state.latePurchaseGoal`이 생긴다. `app`은 구매 또는 강화 목표 앱 ID다. `targetRank`는 강화 목표에만 나오는 실제 도달 단계다. `qualifyingMoves`와 `requiredMoves`의 단위는 조건을 채운 스와이프 횟수다. 한 밀기에서 물리 폭발이 `requiredPhysicalBursts` 이상이어야 한 번 센다.

`quotedP`는 첫 유효 밀기 시 확정된 최대 보상이다. 그 전 조회에는 현재 견적을 표시한다. `paidP`는 이 목표에서 이미 받은 P, `remainingP`는 지금 목표가 구매 가능해지기까지 부족한 P다. 이미 받은 보상이 한도를 채우면 남은 구매 차액은 일반 플레이로 벌어야 한다. 모든 P 값은 십진 문자열과 `Short`를 함께 준다.

```json
{
  "latePurchaseGoal": {
    "app": "ai",
    "targetRank": 20,
    "qualifyingMoves": 8,
    "requiredMoves": 24,
    "requiredPhysicalBursts": 3,
    "quotedP": "12000",
    "quotedPShort": "12K",
    "paidP": "4000",
    "paidPShort": "4K",
    "remainingP": "8000",
    "remainingPShort": "8K"
  }
}
```

지급한 스와이프는 앱 구매 목표에서 `lateChainPaidP`, 강화 목표에서 `frontierChainPaidP`와 각 `Short`를 쓴다. `walletPaid`에는 합산하고 `earned`에는 합산하지 않는다. 지급은 자동이며 앱 구매·강화는 플레이어가 기존 상점 동작으로 선택한다. 기존 파일럿에서는 해당 필드와 정산이 기존대로 동작한다. 테스트 APK 기본 규칙에는 이 파일럿이 꺼져 있으므로 화면 연결 요청은 없다.

## 후기 환생 계승 수입 파일럿

`RuleSet.prestigeCarryPilot`을 켜고 기록 벽에 미도달한 본편에 남은 계승 지급이 있으면 `snapshot().prestigeCarry`를 내보낸다. `wallLevel`은 계승이 끝나는 직전 벽 레벨이며 `remainingP`·`remainingPShort`는 앞으로 받을 수 있는 최대 P다. 아이템이나 직접 수령 버튼으로 소비하는 값은 아니다.

```json
{"prestigeCarry":{"wallLevel":126,"remainingP":"12000","remainingPShort":"12K"}}
```

실제 지급이 있었던 `swipe()`에는 `prestigeCarryPaidP`·`prestigeCarryPaidPShort`가 추가된다. `walletPaid`에는 합산하고, 스와이프 원금 `earned`는 기존 의미를 유지한다.

## 초기화 직후 동기화 안내

본편에서 파일을 받는 공장 초기화 직후 **기존 이력이 있는 동기화가 새로 가능해지고 지급량이 양수**이면, `reset()` 응답에 `syncOffer`가 나타난다. `gb`·`gbShort`는 현재 패스를 포함한 사용 가능 GB를 문자열로 제공한다. 초기화 완료 화면에서 기존 동기화 확인 화면으로 가는 선택에만 사용한다.

```json
{
  "ok":true,
  "syncOffer":{"gb":"3200","gbShort":"3.2K"}
}
```

실제 동기화와 정산은 플레이어 확인 후 수행한다. 확인 카드는 아래 `syncPlan()`으로 견적을 다시 읽는다. 초기화가 실패하거나 동기화 조건이 그대로 잠겨 있거나, 이미 동기화가 가능했던 경우에는 객체를 생략한다. 일반 `snapshot()`에는 이 일회성 안내가 없다. `panel().canSync`와 `state.prestigePayout.gb`는 기존 상시 조회에 쓴다.

## 동기화 확인 견적과 영구 강화

확인 카드를 열 때만 `syncPlan()`을 호출한다. 스와이프 응답에는 견적을 실어 보내지 않는다. 초기화 직후 `syncOffer`로 들어왔든 기존 동기화 타일에서 들어왔든 같은 견적을 사용한다. 잠금 중이거나 일일 도전 중이면 `{"ok":false}`를 반환한다.

### 확정 응답이 유실됐을 때의 상태 확인

`snapshot().cloudSync`로 본편의 동기화 완료 횟수와 현재 GB를 읽을 수 있다. `count`는 정수, `gb`는 정확한 십진 문자열, `gbShort`는 표기용 문자열이다. `panel().state`도 같은 스냅샷 형식을 사용한다.

```json
{"cloudSync":{"count":5,"gb":"3275","gbShort":"3.27K"}}
```

확정 요청 직전 값을 기억하고 응답 유실 뒤 새 스냅샷에서 비교한다. 같은 본편 저장에서 횟수가 올랐으면 해당 기간에 동기화가 완료된 상태다. 묶음 강화의 정확한 랭크는 필요할 때 `panel().cloudShop`에서 확인한다. 새 스냅샷이나 패널을 읽지 못하면 성공·실패를 아직 확인할 수 없는 상태다. 확정 요청을 자동으로 다시 보내지 않는다. [fixture·검수 결과 §10](post-reset-sync.md#10-공식-시작-저장과-확정-응답-유실-복구)

```json
{
  "ok":true,"run":"36:9","quoteId":"<받은 견적 ID>","paidGb":"3200","paidGbShort":"3.2K",
  "gbAfterSync":"3250","gbAfterSyncShort":"3.25K","atCycleCeiling":true,
  "resetLayer":{"points":"12000","pointsShort":"12K","files":"390","filesShort":"390","resets":3,
    "backupRanks":12,"level":42,"apps":14,"appRanks":68,"proApps":3,"eventCards":2,"assistRanks":4},
  "cloudUpgrades":[{"id":"CloudEventSlot","rankAfter":1,"costGb":"20","costGbShort":"20",
    "canBuyNow":true,"canBuyAfter":true,"shortfallGb":"0","shortfallGbShort":"0"}]
}
```

`paidGb`는 패스 포함 지급량, `gbAfterSync`는 이번 지급까지 더한 지갑이다. `atCycleCeiling`은 v3 반복 동기화에만 내려오며 패스 적용 전 지급이 이번 회차 상한에 닿았다는 뜻이다. `resetLayer`는 동기화 직전의 지갑 P, 미사용 백업파일, 이번 주기 초기화 횟수, 백업 상점 강화 단계 합, 레벨, 회차 보유 앱 수와 강화 단계 합, PRO·이벤트 카드 수와 보조 강화 단계 합이다. `apps`에는 새 판의 기본 앱도 포함된다. `cloudUpgrades`는 동기화 뒤 열려 있는 다음 1단계의 실제 가격과 부족분을 보여 준다. `canBuyNow=false`에서 `canBuyAfter=true`로 바뀌는 항목은 이번 동기화로 비로소 살 수 있는 강화다. 기존 `panel().cloudShop`의 동일 `id`에서 이름을 읽는다.

새 확인 화면은 사용자가 본 `quoteId`를 그대로 돌려준다. 동기화만 선택하면 `syncConfirmed`로 `{"quoteId":"<받은 견적 ID>"}`를 보낸다. 영구 강화 1개를 고르면 `syncWithUpgrade`로 아래 값을 보낸다. JVM 개발 서버의 경로는 `/api/syncPlan`, `/api/syncConfirmed`, `/api/syncWithUpgrade`이며 요청 필드는 쿼리 파라미터다. Android 호스트에서는 `WebSession.sync(now, exchange, upgrade, quoteId)`에 연결한다. `syncConfirmed`의 `upgrade`는 생략하고 `quoteId`가 없으면 빈 문자열을 전달한다. 현재 배포 화면의 기존 `sync()` 호출은 계속 동작한다.

```json
{"quoteId":"<받은 견적 ID>","run":"36:9","id":"CloudEventSlot","rankAfter":1,"costGb":"20","paidGb":"3200","gbAfterSync":"3250"}
```

코어는 같은 회차인지, `resetLayer`의 진행과 받을 GB, 강화 전 GB 잔액이 확인했던 값과 같은지 검사한다. 영구 강화는 단계·가격·구매 가능 여부까지 확인한다. 값이 달라졌거나 살 수 없으면 `ok=false`, `reason="sync_requote"`와 현재 `state`가 온다. 두 작업 모두 실행되지 않으며, 화면은 새 견적을 보여 주고 다시 확인을 받는다. 배터리 충전처럼 견적에 영향 없는 시간 경과는 재확인을 요구하지 않는다. 성공하면 `prestigeReceipt.paid`는 기존과 같은 총 지급량이고, 아래 소비 내역은 영구 강화를 고른 경우에만 함께 온다.

```json
{"cloudUpgrade":{"id":"CloudEventSlot","rank":1,"costGb":"20","costGbShort":"20","gbLeft":"3230","gbLeftShort":"3.23K"}}
```

### 파일을 쓰고 한 판 더 진행하는 견적

`syncPlan()`에 `canResetForFilesNow`와 `backupInvestmentsNow`를 추가했다. 지금 가진 파일로 살 수 있는 다음 단계는 `backupInvestmentsNow`에 온다. 파일을 지급하는 공장 초기화가 지금 가능할 때만 `backupAlternative`도 온다. `paidFiles`는 이 판의 파일 지급액, `filesAfterReset`은 합산 잔액이다. `newlyAffordable`은 초기화로 처음 살 수 있게 된 **다음 한 단계**의 목록이다. 목록의 가격은 현재 파일로 각 항목부터 샀을 때의 개별 견적이다.

`canSyncAfterReset`은 지금 공장 초기화한 직후, 추가 밀기 없이 GB를 받는 동기화를 할 수 있는지 나타낸다. 가능하면 `paidGbAfterReset`이 같이 온다. 초기화 직후 기록 조건이 바뀌면 `false`가 올 수 있다. 반복 동기화에만 제공하는 `maxAdditionalGbThisCycle`은 현재 패스 기준 이번 회차 상한과 현재 지급액의 차이다. 0이면 현재 회차의 GB를 더 올릴 여지가 없다. 양수는 이론상 상한까지의 차이로, 확보하는 데 걸리는 시간이나 지급을 보장하지 않는다.

```json
{
  "maxAdditionalGbThisCycle":"0",
  "maxAdditionalGbThisCycleShort":"0",
  "canResetForFilesNow":true,
  "backupInvestmentsNow":[{"id":"Fever","rankAfter":2,"costFiles":"8","costFilesShort":"8"}],
  "backupAlternative": {
    "paidFiles":"40","paidFilesShort":"40",
    "filesAfterReset":"52","filesAfterResetShort":"52",
    "canSyncAfterReset":false,
    "newlyAffordable":[{"id":"Value","rankAfter":3,"costFiles":"18","costFilesShort":"18"}]
  }
}
```

견적은 조회로 끝난다. Android와 JVM 개발 서버 모두 `syncPlan`·`syncConfirmed`·`syncWithUpgrade`를 코어에 전달한다. 기존 `sync` 호출과 공장 초기화 경로도 쓸 수 있다. [같은 저장의 두 선택 재생](post-reset-sync.md#8-같은-저장에서-지금-동기화와-파일-투자)

### 영구 강화 효과 미리보기

`syncPlan().cloudUpgrades[]`와 `panel().cloudShop[]`에 다음 한 단계의 `effects`가 추가된다. 동기화 견적에서는 같은 새 회차에 영구 강화를 사기 전과 산 뒤를 비교한다. 상점에서는 현재 회차의 구매 전후를 비교한다. GB가 부족해도 열린 강화의 효과는 조회할 수 있다. 잠겼거나 다음 단계가 없는 상점 항목과 도전 중인 상점에는 필드가 없다.

```json
{"effects":{"batteryChargeMs":{"before":"55500","beforeShort":"55.5K","after":"53000","afterShort":"53K"}}}
```

| 강화 | `effects` 키 | 단위 및 적용 범위 |
|---|---|---|
| `Recharge` | `batteryChargeMs` | 배터리 한 칸 기본 충전 밀리초. 10단계 보너스 포함 |
| `QuietHours` | `callIntervalSwipes`, `storageIntervalSwipes`, `crashIntervalSwipes` | 각 방해 알림이 등장할 수 있는 밀기 주기. 각 `atLevel`은 등장 시작 레벨이며 쿨다운과 중복 제한은 별도로 적용 |
| `CloudSlot` | `appSlots` | 덱 최대 슬롯 수 |
| `CloudEventSlot` | `eventSlots` | 이벤트 카드 슬롯 수. `atLevel`부터 적용하며, 현재 레벨이 그보다 낮으면 해당 레벨 기준으로 비교 |
| `CloudOffline` | `baseOfflineCapMs` | 기본 오프라인 적립 상한 밀리초 |
| `CloudChain` | `chainBonusTenthsPerLink` | 연쇄 한 단계당 추가 배수의 10배. `10→12`는 연쇄당 추가 ×1.0→×1.2 |
| `KeepShop` | `backupShopStage` | 초기화 횟수와 단계 유지 강화를 반영한 백업 상점 해금 단계 |
| `Discount` | `backupPricePercent`, `backupValuePriceFiles` | 할인 대상에 적용하는 원가 비율 %, 알림 가치 다음 강화의 실제 파일 가격. 피버·스팸 필터·배터리 용량은 할인 제외 |
| `Compression` | `backupFileMultiplierPermille` | 파일 정산 곡선의 기본 배율 ‰. 반올림한 표시용 값이며 판 기록 차감과 최소 지급은 최종 정산에서 적용 |
| `SyncValue`, `AiBoost` | `notificationValuePermille` | 소프트캡을 반영한 백업·클라우드 알림 가치 배율 ‰. 앱과 덱, 개별 연쇄 효과를 적용하기 전의 값 |
| `ValueCap` | `backupValueMaxRank` | 알림 가치의 다음 구매 한도. 알림 가치가 이미 반복 강화로 열렸다면 `effects` 대신 `effectUnavailable: "backup_value_repeatable"` |

`before`·`after`는 원래 단위의 십진 문자열이며 `…Short`는 동일한 단위를 축약한다. 밀리초와 ‰를 시간 또는 배수로 그릴 때는 해당 단위를 반영한다. 단위가 같아도 `QuietHours`의 밀기 주기는 정수 반올림으로 일부 항목만 늘 수 있다. `effectUnavailable`인 항목은 성능 향상으로 소개하지 않는다.

## 지난주 챔피언 (주간전 C1, 일일 도전 주간 L1)

`settleWeekly`가 판을 정산할 때 참가자가 3명 이상인 리그의 1위를 **다음 주 판**에 적는다. 보상 숫자는 바뀌지 않는다.

- 문서: `weekly/{다음 판}/champions/{리그 3자리}` = `{id, name, league, points, face}`. `id`와 `name`은 다음 주 가명(`rank_id(다음 판, uid)`)이라 이번 주 기록 줄과 바로 맞는다. `points`는 지난주 점수다.
- 규칙: 누구나 읽고, 쓰기는 Functions만 한다. `deleteAccount`는 내 왕관 문서도 지운다.
- 앱 `rankTop` 응답: `champ: {name, score, face, me}`(없으면 빠짐)와 각 줄의 `champ: true|false`.
- 검사: `functions/test_weekly_rank.py` `ChampionTest`, `tools/game-page/contesttest.js`.

## 12-23 주간전 마감 알림 (화면 세션)
- `MiruReminderKind.Contest("contest")` 추가. `MiruReminderPolicy.contestCallAt(now, zoneOffsetMs)`가 부를 시각을, `contestEnd(at)`가 주간전 마감(월요일 0시 UTC)을 준다. 호스트는 `Departure.contestAt`에 넣는다.
- 다른 알림은 그대로 하루 한 번. 마감 알림만 앞 알림과 3시간 띄우면 보낸다(주 1회).
- 호스트: 서버가 주간전 기록을 받으면 `contestPlayed(now)`로 그 주를 표시한다.

## 12-23 순위전 참가 마감 (화면 세션, 사용자 지시)
- 주간전과 일일 도전 리그 모두 **한 주가 끝나기 1시간 전**(한국 시간 월요일 오전 8시)부터 새 순위 도전을 받지 않는다. 결과는 그대로 월요일 0시 10분 UTC(오전 9시 10분).
- core `Contest.CLOSE_MS` = 1시간, `meta.contest.closesAt` 추가(`endsAt`은 그대로). 서버 `RANK_CLOSE_MS`와 같은 값인지 `CloseTest`가 확인한다.
- `beginContest`·`beginWeeklyL1`은 이때 `week_closed`로 거절한다. 휴대폰 시계를 돌려도 서버 시각으로 막는다. 마감 전에 시작한 도전은 끝까지 하고 제출할 수 있다.
- 연습과 일일 도전 보상(조각)은 마감 뒤에도 그대로.
- 피버 주간(12-23): `Contest.Play`만 터뜨림 1번마다 피버를 `FEVER_BURST_BP`(800 = 8%)씩 더 채운다. 피버 중에는 안 찬다. 본 게임의 피버 충전은 그대로. 서버 재생도 같은 코어를 써야 점수가 맞는다.
- 순위 응답 `of`(12-23): 그 리그에 기록이 있는 사람 수. 20명 미만이면 목록 길이와 같다. 읽기 실패 시 목록 길이. 화면이 실제 상품을 그리는 데 쓴다.
- `offline()`이 출석을 대신 받지 않는다(12-23). 출석은 `attend`를 부를 때만 처리되고 보상·연속 규칙은 그대로다. 사용자 결정 "출석은 직접 눌러야 받음"과 어긋나 있었다.
