# 〈방해 금지!〉 규칙별 비교작과 적용

## 1. 우리 게임과 닮은 규칙

장르 이름보다 플레이어가 하는 선택, 그 선택이 판이나 경제를 바꾸는 방식, 결과가 보이는 시점으로 비교작을 골랐다. 외부 링크는 고정 커밋의 원본 코드다. 매출, 리텐션, 현재 시장 순위는 이 자료에서 판단할 수 없다.

| 우선 | 카테고리 · 비교작 | 정확히 닮은 부분 | 우리 게임에 옮긴 판단과 검수 |
|---|---|---|---|
| 1 | 낙하 연쇄와 퍼즐 안내 · **Panel Attack** | 교환 이후 매치를 검사하고, 이어지는 패널이 남아 있는 동안 같은 연쇄로 센다. 퍼즐 안내는 플레이어가 수행한 교환을 해답과 대조한다. | 우리 판에서는 줄 제거가 새 이웃을 만든다. 무폭발이 이어지면 첫 줄 하나를 제안하고, 다음엔 남은 두 앱만 강조한다. 연쇄는 원래 두 앱이 실제로 합쳐져 폭발한 때 확인한다. [`Stack.lua` L921–943](https://github.com/panel-attack/panel-game/blob/3d8022b65f5cd572e03c4f17fa8038ede06d1f79/common/engine/Stack.lua#L921-L943) · [`PuzzleHintHelper.lua` L75–118](https://github.com/panel-attack/panel-game/blob/3d8022b65f5cd572e03c4f17fa8038ede06d1f79/client/src/PuzzleHintHelper.lua#L75-L118) |
| 1 | 제거로 판을 재배치하는 퍼즐 · **Same Game** | 타일을 지운 뒤 남은 타일을 압축한다. 압축을 마친 배치에서 다음 수가 가능한지 확인한다. | 우리 판은 세로 한 줄에서 압축에 이어 새 알림이 떨어진다. 처음부터 보이던 두 앱으로 성립하는 연쇄와 우연히 떨어진 앱이 만든 추가 폭발을 구분한다. [Simon Tatham’s Puzzles Android 포트, `samegame.c` L1322–1357](https://github.com/chrisboyle/sgtpuzzles/blob/d1e10eb57dd80af4999e698a9ab31f546e9a0b9d/app/src/main/jni/samegame.c#L1322-L1357) |
| 2 | 중첩 환생 · **Antimatter Dimensions** | Big Crunch가 하위 회차 보상을 지급한다. 상위 환생인 Eternity는 먼저 자기 보상을 확정하고 Infinity 자원과 진행을 정리한다. 일부 이정표에 따라 기존 기능을 보존한다. | 파일·GB 각각이 다음 회차에서 어떤 선택을 더 빨리 여는지 잰다. 같은 저장에서 파일 투자와 클라우드 동기화 후 첫 구매·첫 계단·다음 동기화 간격을 각각 측정한다. [`big-crunch.js` L39–74](https://github.com/IvarK/AntimatterDimensionsSourceCode/blob/5409e320cecef96a917cca1dfb68f1f183e499ca/src/core/big-crunch.js#L39-L74) · [`eternity.js` L67–126](https://github.com/IvarK/AntimatterDimensionsSourceCode/blob/5409e320cecef96a917cca1dfb68f1f183e499ca/src/core/eternity.js#L67-L126) |
| 3 | 부재 시간 정산 · **Kittens Game** | 실제 경과 시간에 따라 오프라인 진행을 계산하고 짧은 부재와 상한을 처리한다. 조건에 따라 진행 상한과 큐 처리가 달라진다. | 우리 기준은 지급 P와 돌아오자마자 쓸 수 있는 배터리를 같은 복귀에서 읽고, 이전 목표를 이어 갈 수 있는지 확인하는 것이다. 같은 방전 저장을 45초·90초·15분 부재로 재생했다. [`time.js` L233–266](https://github.com/nuclear-unicorn/kittensgame/blob/30231f6b3fed3d47c2a7b16297efc54f43334419/js/time.js#L233-L266) · [우리 복귀 검증 §2](../balance/battery-return-play.md#2-실제-첫-방전-저장의-짝-재생) |
| 4 | 선택형 시즌 전시와 지난 시즌 수집 · **Habitica** | 시즌 일정에 해당하는 품목을 추려 일부만 전시한다. 지난 연도의 시즌 세트가 카탈로그에 남는다. | 우리 전시에는 현재 시즌 대표품과 확정 교환 경로를 둔다. 일반·랭커의 파츠 구매 가능 개수와 시즌 종료 잔액을 분리해 조각 가격을 검증한다. [`shop-featuredItems.js` L81–93](https://github.com/HabitRPG/habitica/blob/994a54cd68387817fb0ab2bdb82f07206c2fda98/website/common/script/content/shop-featuredItems.js#L81-L93) · [`seasonalSets.js` L1–49](https://github.com/HabitRPG/habitica/blob/994a54cd68387817fb0ab2bdb82f07206c2fda98/website/common/script/content/constants/seasonalSets.js#L1-L49) |
| 5 | 확정 구매와 진행 가속 · **Antimatter Dimensions 상점** | 특정 진행 축을 연 뒤 전용 구매를 제공한다. 시간 도약과 꾸미기 잠금 해제는 별개의 혜택이다. | 같은 저장에서 패스 가속으로 줄어든 시간, 자유롭게 쓸 수 있는 데이터, 확정 소장품을 따로 기록한다. 데이터 환산 뒤에도 셋의 차이가 보이게 한다. [`shop-purchases.js` L12–101](https://github.com/IvarK/AntimatterDimensionsSourceCode/blob/5409e320cecef96a917cca1dfb68f1f183e499ca/src/core/secret-formula/shop-purchases.js#L12-L101) |
| 검증 공통 | 판 단위 재생 · **Panel Attack** | 저장된 플레이의 특정 시점까지 같은 입력을 재생하고 판 상태를 검사한다. | 우리 실험도 같은 초기 판·덱·시드에서 제안 경로와 기존 경로를 짝짓는다. 시뮬의 최적 선택과 실제 플레이어의 선택은 별개의 지표다. [`StackReplayTests.lua` L50–93](https://github.com/panel-attack/panel-game/blob/3d8022b65f5cd572e03c4f17fa8038ede06d1f79/common/tests/engine/StackReplayTests.lua#L50-L93) |

## 2. 이번 적용 — 무폭발 뒤 판 읽기

1. 무폭발 밀기 두 번 뒤, 지금 판의 앱 두 줄을 두 수로 붙여 폭발시킬 수 있으면 첫 줄을 제안한다. 이미 한 번에 합칠 수 있거나 두 수를 쓸 배터리가 없으면 제안하지 않는다.
2. 첫 줄을 밀어 예상한 세 줄이 실제 판에 남으면, 목표인 두 앱만 전달한다. 사이에 무엇을 밀지 플레이어가 결정한다.
3. 직후 밀기에서 원래 두 앱이 합쳐져 폭발한 경우에만 완료를 전달한다. 제안은 선택 사항이고 지급 P·배터리·낙하 확률은 기존 규칙대로 계산한다. 일일 도전에는 나오지 않는다.

| 같은 판 두 수 재생 | 조건을 만족한 판 | 두 수 단서가 나온 판 | 물리 폭발 1회 이상 기존 → 후보 | 한 수에서 물리 폭발 2회 이상 기존 → 후보 |
|---|---:|---:|---:|---:|
| 무작위 75% 선택으로 수집 | 35 | 28 | 24 → 29 | 5 → 7 |
| 기본 힌트 선택으로 수집 | 6 | 5 | 3 → 5 | 0 → 0 |
| 합계 | 41 | 33 | **27 → 34** | **5 → 7** |

각 입력 정책에서 80개 시드를 100수까지 재생해 얻은 관측이다. 표의 후보는 첫 수를 따르고 플레이어가 정확한 두 번째 수를 고른 경우다. 새 화면을 본 플레이어도 성공할 확률이나 학습 효과를 뜻하지 않는다. 고정 판에서 보충 시드 128개를 별도로 시험했고, 코어 255개 테스트에서 첫 수·준비·완료, 거절된 입력 후 유지, 재시작 후 해제까지 확인했다. [화면 계약과 JSON 예시](../balance/api-changes.md#판-읽기-단계)

## 3. 화면 연결 뒤 비교 기준

첫 10분의 같은 구간에서 판 읽기 단서가 켜진 그룹과 기존 그룹을 비교한다. 화면이 실제로 제안을 보여 준 경우에만 노출로 센다. 노출 후 두 수 안에 물리 폭발을 만들었는지와, 그 후 **단서 없이** 다음 두 수 연결을 만들었는지를 분리한다. 무폭발 연속 길이와 노출 직후 조작 중단도 함께 본다. 두 번째 수를 맞히는 것만 늘고 단서가 없을 때 연결을 읽는 비율이 유지된다면, 강조 빈도를 키울 근거는 없다.

## 4. 내부 원본과 재현

- 기준 `ccr-balance-port` `6a347cc6a61f9dc6499e31692e1db0938b9a3bc1`. `docs/design/core-design-roadmap.md` §2·4의 판 읽기 우선순위와 `docs/balance/battery-return-play.md` §2의 방전 저장 짝 대조를 이어받았다. [우선순위 원본](core-design-roadmap.md#2-개발-순서) · [복귀 원본](../balance/battery-return-play.md#2-실제-첫-방전-저장의-짝-재생)
- 이번 `ccr-balance-port`. `core/src/main/kotlin/com/graviton94/notificationcleaner/core/ChainReading.kt`의 `cue`·`record`, `WebSession.kt`의 `swipe`·`snap`, `core/src/test/kotlin/com/graviton94/notificationcleaner/core/ChainSetupTest.kt`의 두 수 짝 재생과 응답 검수. `./gradlew --offline -p core test` 실행 후 테스트 XML의 `CHAIN_SETUP` 두 줄에서 표를 재현할 수 있다. [코어 규칙](../../core/src/main/kotlin/com/graviton94/notificationcleaner/core/ChainReading.kt) · [재생 테스트](../../core/src/test/kotlin/com/graviton94/notificationcleaner/core/ChainSetupTest.kt)
