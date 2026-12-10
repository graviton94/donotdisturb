# 공개 증분 게임의 경제 구현 대조와 코어 최적화

2026-12-10 · 기준 브랜치 `ccr-balance-port` · 기준 커밋 `0aa8f47706bf0331cc2c7c3ef139bfb53228c267`

## 1. 원본 규칙과 적용 판단

제작자 또는 라이브러리 관리자가 공개한 아래 구현을 실제로 읽었다. 게임에서 어떤 계산을 쓰는지는 원본으로 확인하고, 유지율·매출·지불 의향은 우리 테스트와 장부로 판단한다. 이번 구현은 기존 Kotlin 코어에 맞춰 작성했다.

| 축 | 공개 구현에서 확인한 방식 | 〈방해 금지!〉에서 활용할 방식 |
|---|---|---|
| **가격·대량 구매** | **Antimatter Dimensions**는 비선형 가격의 불가 지점을 두 배씩 탐색한 다음 이진 탐색한다. 누적 비용은 큰 항부터 더하며, 값이 더 이상 변하지 않으면 계산을 줄인다. **break_eternity.js**는 일정한 기하 가격에 합계와 구매 가능 수를 닫힌식으로 제공한다. | `Progression.cumulativePrice`는 이미 100단계 가격 구간을 정수 분수로 합산하고, `Engine.buyTailRanks`는 **누적 비용**으로 두 배 탐색과 이진 탐색을 한다. 명목 최고 가격과 합계의 차이, 개별 구매의 바닥 처리까지 원 단위로 유지한다. 새 가격 구간을 넣을 때 `잔액 = 견적−1, 견적, 견적+1`과 구간 경계를 고정 검사한다. [AD 수학 원본 L26–97](https://github.com/IvarK/AntimatterDimensionsSourceCode/blob/5409e320cecef96a917cca1dfb68f1f183e499ca/src/core/math.js#L26-L97) · [break_eternity 합계·구매량 L1576–1603](https://github.com/Patashu/break_eternity.js/blob/80aa812ee46f70594ad401240b96d139268e5686/src/index.ts#L1576-L1603) |
| **레벨링·환생** | **Antimatter Dimensions**의 Big Crunch는 획득 재화, 활동·실제 시간, 분당 성과 기록을 함께 남긴다. **Trimps**의 Portal은 회차를 끝내고 다음 회차의 선택에 영구 재화를 연결한다. | 첫 앱·5/6티어·Lv124 같은 문턱에 각각 `가능`, `실제 구입`, `첫 사용`을 남긴다. 환생의 성공은 ‘이전 벽 재도달’과 ‘이전 벽을 넘어 새 앱을 사기’로 나눈다. 두 회차에서 각각 다른 덱·파일·GB 지출이 이기는 조건을 같은 예산으로 대조한다. [AD 환생 기록 L65–105](https://github.com/IvarK/AntimatterDimensionsSourceCode/blob/5409e320cecef96a917cca1dfb68f1f183e499ca/src/core/big-crunch.js#L65-L105) · [Trimps `portalClicked` L1665–1740](https://github.com/Trimps/Trimps.github.io/blob/b9edb1dfee270ebf81bef8d934dc71276bf8d963/main.js#L1665-L1740) |
| **재화 흐름과 정산** | **Kittens Game**의 Redshift는 생산률을 먼저 갱신해 경과 시간에 적용하고, 자원 상한을 별도로 집행한다. **Trimps**의 구매는 계산한 수량이 가능할 때 가격을 차감한 후 보유 수와 건설 대기열을 바꾼다. | 지갑의 `발행`, `차감`, `초기화 소각`, `기말`과 상한에 걸려 발행되지 않은 금액을 별도로 본다. ★·파일·GB나 시즌 조각을 다른 자산으로 바꿀 때 양쪽 원장과 기존 정산 경로를 묶어 검사한다. 백그라운드 정산과 밀기·피버·패스 만료는 상태 경계가 다르므로 기록도 분리한다. [Redshift L191–208](https://github.com/nuclear-unicorn/kittensgame/blob/30231f6b3fed3d47c2a7b16297efc54f43334419/js/time.js#L191-L208) · [자원 상한 L843–878](https://github.com/nuclear-unicorn/kittensgame/blob/30231f6b3fed3d47c2a7b16297efc54f43334419/js/resources.js#L843-L878) · [Trimps 건설 차감 L4835–4865](https://github.com/Trimps/Trimps.github.io/blob/b9edb1dfee270ebf81bef8d934dc71276bf8d963/main.js#L4835-L4865) |
| **과금 가격·효율** | **Antimatter Dimensions**는 반복 영구 배수, 오프라인 시간 도약, 확정 꾸미기 선택의 상품을 두고, 실제 진행 축이 열린 뒤 관련 상품을 열며 중첩 한계와 시간 도약의 제한을 표시한다. | 상품마다 **자유 데이터, 확정 구성품의 대체가, 실제로 절약한 활성·달력 시간**을 따로 계산한다. 같은 P 증가가 구매 시간도 줄였으면 경제 가치 합산은 한 번이다. 유료 가속 후보는 세션당 유효 구매를 만든 경우를 본다. 공용 지갑을 많이 주는 대신 상품의 지정 용도가 실제로 쓰이는지 확인한다. [AD 상품 L12–38](https://github.com/IvarK/AntimatterDimensionsSourceCode/blob/5409e320cecef96a917cca1dfb68f1f183e499ca/src/core/secret-formula/shop-purchases.js#L12-L38) · [시간과 꾸미기 L69–101](https://github.com/IvarK/AntimatterDimensionsSourceCode/blob/5409e320cecef96a917cca1dfb68f1f183e499ca/src/core/secret-formula/shop-purchases.js#L69-L101) |
| **시뮬레이션 비용** | **Kittens Game**은 계산된 생산률을 반복 기간에 재사용하고, **Antimatter Dimensions** 일괄 구매 함수는 이미 구해 둔 다음 가격을 받아 다시 계산하는 비용을 줄인다. | JFR에서 발견한 반복 산술부터 제거한다. 같은 덱 시너지 조합에서 상한을 적용한 정수 분수를 재사용한다. 다음 후보에서도 프로파일로 빈도와 비용을 확인하고 원래 정산과 바이트 단위로 대조한다. [Kittens Game 생산률 L191–196](https://github.com/nuclear-unicorn/kittensgame/blob/30231f6b3fed3d47c2a7b16297efc54f43334419/js/time.js#L191-L196) · [AD 가격 재사용 L39–57](https://github.com/IvarK/AntimatterDimensionsSourceCode/blob/5409e320cecef96a917cca1dfb68f1f183e499ca/src/core/math.js#L39-L57) |

우리 경제의 기존 84일 장부 40계정·15종·600행을 다시 검산한 결과 `기초 + 발행 − 소비 − 소각 = 기말` 오차는 0건이다. 이 데이터에서는 무과금 84일 데이터 공급 중앙이 6,360, 소비 중앙이 6,182.5다. 해당 모델은 ★를 지속 구매하고 수동 교환소·주간 순위는 이용하지 않는다. 새 시즌·EX·데이터 상품을 비교할 때는 실제 소각처와 구매 선택을 먼저 추가해야 한다. 정적 할인표만으로 데이터 초과 공급을 판단하면 이 행동 차이가 빠진다. [재화와 시뮬 가정 §7](../bible/04-economy.md#7-84일-현행-코어-검산)

과금 후보의 반례도 이미 있다. 강화 견적권 119개 짝 재생에서 활성 시간 절약 중앙은 3초였고, 1분 이상 아낀 경우는 5개뿐이었다. 현재 제품 가치는 ₩22/데이터 기준표를 유지하되, **막힌 저장에서 얼마를 쓰면 실제로 다음 구매가 열리는지**를 먼저 재생한다. ‘기회 수’와 매출은 다른 지표로 본다. [데이터 환산 §1–2](../bible/17-value-standard.md) · [45 데이터 견적권 측정 §2](upgrade-quote-census.md#2-빈도와-구매-단축)

## 2. 실제 변경과 결과

첫 42일의 5프로필 × 2시드 실행을 JVM Flight Recorder로 계측했다. 첫 실행에서 `Engine.valueAfterMultipliers`가 포함된 표본의 할당 추정치는 전체의 45% 수준이었다. 프레임은 반복해서 시너지의 분자·분모 및 같은 상한을 만들고 있었다. 가격 탐색이나 레벨 표의 잠금을 첫 대상으로 고를 근거는 약했다.

`Engine`에서 권역 보너스·기능 보너스·다양성 세트 수가 동일하면 상한을 적용한 시너지 분수를 재사용한다. 공약수를 먼저 약분하고 마지막에 기존 방식으로 정수 나눗셈을 한 번 한다. 연쇄·앱 효과·별의 곱은 `Long`에 정확히 들어갈 때 묶고, 넘으면 `BigInteger`로 곱한다. 엔진·스레드별 64칸에서 분수만 보관하고 같은 칸의 다른 조합은 다시 계산한다.

| 고정 작업 | 기존 | 변경 후 |
|---|---:|---:|
| JFR 없이 실행한 42일 작업 | 26.002초 | 24.548초 (5.6% 단축) |
| JFR을 켠 별도 실행 | 30.347초·25.384초 | 27.581초 |
| 첫 기존 JFR과 최종 JFR의 전체 할당 추정치 | 86.06 GB | 65.94 GB (23.4% 감소) |
| 정산 함수가 포함된 스택의 할당 추정치 | 39.02 GB | 17.97 GB (53.9% 감소) |
| 구매·환생·해금·누적 성장 등 출력 | 71 파일 | 71/71 바이트 단위 일치 |

위 시간은 이 실행 환경의 관측값이다. 프로파일러를 켠 실행에는 변동이 있어 단일 5.6%를 모든 환경의 속도로 일반화하지 않는다. 할당은 `jdk.ObjectAllocationSample.weight`를 합친 추정치이며, 정산 함수 수치는 해당 함수가 스택에 있는 표본만 합산했다. 최대 메모리 점유량과는 다른 지표다. 코어 테스트 250개 통과. 그중 추가 검사는 상한 안팎 160개 정산에서 원래 분수를 직접 계산해 비교하며 340자리 수와 `Long`의 곱 범위를 넘는 입력을 포함한다.

파일 검증은 모든 파일의 상대 경로와 SHA-256을 정렬해 비교했다. 기준과 최종 실행의 `digest + 두 칸 + 상대 경로 + 줄바꿈` 목록의 SHA-256은 `fe223d580cac6a921033c55cc3d42493067d565b19a3851c641976109a0355b0`이다.

## 3. 다음 대조부터 적용할 검수 순서

1. **같은 판, 같은 입력으로 원인을 분리한다.** 첫 방전·복귀 묶음은 45초·3스와이프와 15분 정책을 나란히 돌린다. 레벨 문턱, 앱 가격, 연쇄 지급 중 하나만 바꾼 다음 첫 구매·첫 강화·첫 편집·환생 기회를 기록한다. [현행 개발 순서와 첫 실험 §2·4](../design/core-design-roadmap.md)
2. **후보 수를 줄인 뒤 긴 시뮬로 간다.** 고정 저장에서 목표에 실제로 도달한 후보만 42일 중간 비교에 넣는다. 가격·패스·환생을 바꾸는 채택 후보는 84일 5프로필 × 8시드와 168일 장기에서 비교한다. 상한에서 실효가 사라지는 효과와 증가량은 공식 표시 전에 따로 검산한다.
3. **장부와 구매 효용의 근거를 연결한다.** 기존 데이터·P·배터리·파일·GB 원장에 한 상품의 소비를 가정으로 얹을 때는 기초, 실제 구매, 실제 사용, 지급·소각, 기말을 모두 적는다. 통제 저장의 활성·달력 절약과 자연 진행에서의 구매·재사용을 각각 확인한다. 과금 단계의 지급은 같은 상태에서 검산하고, 장기 순서 변화는 플레이 경로를 추적한다.
4. **빠른 경로는 결과 일치로 검수한다.** 배터리 충전·오프라인처럼 구간 내 생산률이 일정한 경우에만 이벤트 사이를 건너뛰는 후보를 검토한다. 피버 시작과 끝, 패스 만료, 판의 RNG 또는 가격표가 바뀌는 지점은 각각 기존 엔진 결과와 대조한다. 양쪽이 같을 때만 속도 비교를 채택한다.

## 4. 재현과 내부 원본

기준과 새 커밋을 각각 빌드한 뒤 서로 다른 빈 출력 경로를 사용한다. 반복 측정 때는 실행 순서를 뒤집었다. 오래된 `long-growth` 출력이 남아 있으면 해당 계정을 건너뛴다.

```bash
./gradlew --offline -p core test
./gradlew --offline -p tools/economy-sim installDist
unset SIM_RULES SIM_PLAYER SIM_DECK_UPGRADE_POLICY SIM_SYNC_AFTER_RESET
export SIM_SCREEN_ONLY=1 SIM_LIVE_RULES=1
export JAVA_OPTS='-Xmx3g -XX:ActiveProcessorCount=4 -XX:StartFlightRecording=filename=/tmp/economy-bench.jfr,settings=profile,dumponexit=true'
time tools/economy-sim/build/install/economy-sim/bin/economy-sim long-growth /tmp/economy-bench-fresh 42 2 all 4 15 Best Synergy 1,4
```

| 대상 | `ccr-balance-port` 내부 원본과 위치 |
|---|---|
| 시너지 재사용과 정수 정산 | `core/src/main/kotlin/com/graviton94/notificationcleaner/core/Engine.kt`의 `deckScale`, `valueAfterMultipliers` |
| 독립 정산 검증 | `core/src/test/kotlin/com/graviton94/notificationcleaner/core/CoreRulesTest.kt`의 `reusedDeckScaleMatchesTheUnreducedFormulaAtAndBelowTheCap` |
| 가격과 레벨 | `core/src/main/kotlin/com/graviton94/notificationcleaner/core/Progression.kt`의 `cumulativePrice`, 같은 폴더 `Rules.kt`의 `levelP`·`levelFor`, `Engine.kt`의 `buyTailRanks` |
| 원장과 장기 시뮬 | `tools/economy-sim/src/main/kotlin/EconomyLedger.kt`의 `economyLedger`와 `LongGrowth.kt`의 `longGrowth` |
