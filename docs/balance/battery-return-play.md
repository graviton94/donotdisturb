# 방전 때 고른 다음 앱과 복귀 시 첫 수

기준 브랜치 `ccr-balance-port`, 기준 커밋 `7b1ac43166d672df2a59bf55879e984df9e0feb9`. [개발 우선순위 §2·4](../design/core-design-roadmap.md)

## 1. 코어에서 바꾼 플레이

- 방전 직전의 앱 목표를 유지한다. 마지막 밀기로 처음 열린 앱도 기억하며, 지금 열린 앱을 다 샀다면 이번 회차에서 레벨을 올려 열 수 있는 가장 가까운 앱을 고른다. 예를 들어 지갑 P는 충분한데 레벨이 부족하면 ‘살 수 있음’이 아니라 해금에 필요한 회차 P를 준다. 저장 필드는 기존 `batteryGoalApp`이다.
- 복귀 직후 살 수 있으면 바로 그 앱을 가리키고, 받아야 도달하는 기존 P 보상이 있으면 수령으로 이어진다. 한 수로 구매가 가능하면 같은 판과 RNG, 시간으로 기존 코어를 미리 실행해 확인한 줄을 제안한다. 실제 스와이프·구매가 완료될 때마다 다시 현재 가격과 목표를 읽는다. 추천 조회는 저장된 RNG를 소비하지 않는다.
- 앱이 멀면 눈앞의 판에서 지금 가능한 연쇄를 알려 준다. 곧바로 폭발하는 줄도 기존 추천보다 지갑 P 또는 회차 P를 낮추면 복귀 안내에서 감춘다. 두 수가 필요한 ‘연쇄 준비’는 설명 단서로 둔다. 플레이어는 다른 줄을 밀 수 있고, 두 번째 수는 판에서 고른다.
- 가격·보상·충전 간격은 같은 조건으로 비교했다. 현재 화면이 읽는 `nextActions`에도 저장한 앱의 구매 또는 실제 목표를 좁히는 강화가 들어간다. `resumeGoal` 카드와 짧은 복귀 조회는 아래 화면 인계를 따른다. [예시 JSON과 필드 계약](api-changes.md#복귀-목표와-실제-판의-한-수)

## 2. 실제 첫 방전 저장의 짝 재생

현재 본편 기본 규칙으로 무과금 `Best`와 `Novice`, 각 시드 1~8의 첫날을 실행하고, 처음 0칸이 된 순간을 캡처했다. 두 갈래는 같은 저장·15분 부재·오프라인 정산액을 쓴다. 일반 갈래는 저장 목표가 없는 현재 추천 목록으로 첫 행동을 고르고, 복귀 목표 갈래는 새 목표 견적을 쓴다. 두 정책 모두 이후에는 같은 수동 밀기 추천으로 진행하다 목표 앱이 열린 순간 구매한다. 45초 정책은 최대 3번 밀며, 키고 나서 15분 하는 별도 정책도 대조했다. 90초는 긴 정책에서 같은 목표의 구매를 본 값이다. 실측 세션의 시트 방문·눈으로 판을 보는 시간·테스터 선택은 따로 봐야 한다.

첫 설계에서는 선을 따라서만 밀게 했더니 Best 시드 6의 구매가 6초에서 21초로 늦었다. 그래서 복귀 시 곧바로 터뜨릴 수 있는 줄도 기존 추천보다 실수입이 낮으면 제시하지 않는다. 두 수 단서는 다음 일정을 확인하려는 사람에게 선택으로 제공하고, 기본 구매 대조에서는 자동으로 따르지 않는다.

| 관측 | 기존 추천 | 복귀 목표 |
|---|---:|---:|
| 첫 방전에 저장된 앱 목표 | 9/16 | **16/16** |
| 복귀 후 45초·최대 3스와이프에 목표 구매 | 3/16 | 3/16 |
| 복귀 후 90초 내 목표 구매, 15분 대조 | 11/16 | 11/16 |
| 15분 안에 목표 구매 | 13/16 | 13/16 |
| 15분 안에 구입한 13판의 구매 시각 중앙 | 30초 | 30초 |

이 16개 저장에서 보강된 경로는 목표 노출의 빈틈을 메웠고 구매 시각은 짝별로 모두 같았다. 7판에서는 가장 가까운 앱의 레벨 조건이 15분 부재 후에도 남았다. 즉시 폭발 단서는 6판, 두 수 선택 단서는 2판에 남았다. 특정 줄을 따라 하는 비율이나 실제 복귀율, 구매 단축 효과는 실기기에서 판단한다. [최종 짝 재생](battery-return-play-data/paired.csv) · [초기 안내를 강제한 대조](battery-return-play-data/forced-cue.csv)

코어 테스트 254개 통과. 별도 판에서는 기존 힌트 줄을 밀어도 앱을 살 수 없고, 견적이 찾은 실제 한 수를 밀면 바로 거래할 수 있음을 고정했다. JVM HTTP에서 방전 목표 저장 → 복귀·충전 → 견적 조회 → 실제 앱 구입 → 저장에서 목표 제거를 확인했다.

## 3. 화면 세션 인계

1. 첫 방전 카드에 `state.batteryRecovery.goal`의 앱과 해금 레벨 또는 부족 P를 붙인다. 목표를 직접 바꾸는 경우 `setBatteryGoal` 성공 응답을 저장하고, 앱이 이미 샀다면 그 줄을 닫고 기존 상점으로 돌아간다.
2. 복귀 카드에서 `offline.resumeGoal`을 한 번 읽는다. 짧게 비웠을 때는 전경에서 `resumeBatteryGoal()`을 한 번 호출한다. 즉시 구매는 기존 상점의 `appId`로 간다. `purchase_in_one`과 `burst`는 현재 `run`과 `atSwipe`, `rowId`가 맞을 때만 한 줄을 강조한다. `setup`은 눌러 볼 수 있는 선택 단서로 두고 두 번째 수는 보여주지 않는다.
3. 실제 구매·밀기·강화는 원래 API로 처리한다. 판 변경, 덱 변경, 다른 입력과 초기화가 발생하면 기존 정산 응답으로 목표와 줄을 갱신한다. 새 알림·광고·자동 플레이는 이 카드에 필요 없다. 첫 비공개 테스트에서 복귀 후 90초 안에 목표 구매·강화·밀기가 시작되는지 기존 계측으로 비교한다. [실기기 대조 기준 §4](../design/core-design-roadmap.md#4-첫-개발-묶음과-채택-기준)

## 4. 재현과 원본

```sh
./gradlew --offline -p core test
./gradlew --offline -p tools/economy-sim installDist
SIM_SCREEN_ONLY=1 SIM_LIVE_RULES=1 tools/economy-sim/build/install/economy-sim/bin/economy-sim \
  battery-return-audit /tmp/dnd-battery-return-audit.csv 8
```

`core/src/main/kotlin/com/graviton94/notificationcleaner/core/Engine.kt`의 `nextLockedShopApp`과 `immediateBurst`, 같은 경로 `WebSession.kt`의 `returnGoal`·`offline`·`resumeBatteryGoal`, `core/src/test/kotlin/com/graviton94/notificationcleaner/core/BatteryRecoveryTest.kt`, `tools/economy-sim/src/main/kotlin/BatteryReturnAudit.kt`를 읽는다.

## 5. 화면 통합 검수

화면 `ccr-9efafd3c-bh5fdz` `875dc09c562c0b9d07d3741eac551a0471582146`을 `ccr-balance-port`의 `469aed6b25b4cc50be68b394bc5e58eba06c7d4b`로 병합했다. 화면 쪽 기존 성공 항목과 두 실패의 재현 조건은 `docs/status/screen.md` 맨 위 세 항목에 있다. 통합 로컬 JVM은 네 복귀 경로의 실제 응답, 15분 정산 후 `resumeGoal`, 목표 삭제를 확인했다. [네 판의 개발 서버 주소](api-changes.md#통합-검수용-복귀-판)

| 항목 | 코어에서 확인한 결과 | 화면 세션에 요청 |
|---|---|---|
| `paneltest.js` | 새 게임 시드 5에서 Lv25 기본 치트를 적용하니 `panel().apps`에서 손전등·계산기 등 미보유 앱을 실제로 살 수 있다. | 테스트가 시작되기 직전 시드와 Lv25 치트가 적용됐는지, 상점 시트 상태와 `data-act="buy"` 선택자를 확인한다. 실제 브라우저 실패 원인은 추가 확인이 필요하다. |
| `costest.js` | 시즌 운영 중 기본 탭은 시즌이다. `mint_shade`는 현재 조각으로 살 수 있는 기본 교환 상품이다. | 교환소를 연 다음 `[data-cbtab="classic"]`을 눌러 기본 탭에서 구매를 확인한다. |
| 계절 의상 | `miru_outfit_raincoat`는 저장·장착 호환용 예시다. 시즌 시작, 공개 후, 보관 기간 모두 교환 제안과 구매가 거절됨을 확인했다. | 스킨 출시 때 실제 의상 에셋과 교환 등록을 같이 검수한다. |
| 연쇄 계측 | `chainReadingResult`는 코어가 추적한 두 수에 대해서만 온다. 화면 세션의 `guided:false`는 그 단서를 표시하지 않은 경우이고 독립적인 연쇄 전체를 세는 지표로는 부족하다. | `guided` 계산에서 직전 노출과 `run·atSwipe·matchIds`를 대조한다. 단서 없이 다음 연결을 읽는 지표는 기존 연쇄·플레이 측정과 따로 본다. |

Android 호스트는 Play 확인과 정산이 끝나기 전에 추정 구매 상태가 먼저 뜨지 않도록, 정산이 예정된 복귀의 짧은 목표 조회를 보류한다. Kotlin 컴파일 시도는 기존 Kakao SDK 의존성을 받는 요청에 403이 반환돼 브리지 소스 컴파일 단계까지 가지 못했다. [호스트 브리지](../../app/src/main/java/com/graviton94/notificationcleaner/GameBridge.kt)
