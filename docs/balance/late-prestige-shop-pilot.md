# 환생 상점 고정 예산 재생

2026-12-06. 기준은 `ccr-balance-port` `37211e662c3e74d1759cf2fcffd107884b59a3bf`, `docs/balance/late-continuation-pilot.md` §1–4다. **첫 두 세션의 수입만 보고 환생 상점에서 사는 방식은 운영 추천으로 채택하지 않는다.** 파일 구매 후보는 기존 성공 하나를 잃었다. GB 구매 후보는 성공 하나를 만들고 다른 하나를 잃었다. [직전 시험](late-continuation-pilot.md)

## 1. 같은 환생 시점과 잔액에서 시작

168일 처음부터 현행 화면 기준 시뮬을 돌려 광고 시드 3과 터보 시드 7의 후반 회차를 찾았다. 기존 마지막 앱 구매일과 **131.5090625일·116.0000347일**로 일치했다. 직전 시험과 같은 24판을 다시 찾았다. 이전 벽은 Lv99~122, 파일 수입 완충이 관찰된 판은 15개, 파일 누적이 0인 판은 9개다. 24판 모두 기존 경로에서 벽을 넘긴 세션과 바로 앞 세션의 시작 지갑으로는 덱에서 가장 싼 유효 P 강화를 살 수 없었다.

각 분기는 초기화나 동기화 직후 상점에서 사기 전의 같은 세이브, 난수, 파일·GB 잔액을 받는다. 기존은 백업 상점에서 가격이 최저가의 2배 이내인 `Value`를 우선하고, 클라우드 상점은 최저가부터 산다. 후보는 한 상점만 교체한다. 장착 앱마다 알림 1,000개를 연쇄 0과 3으로 터뜨렸을 때의 수입 견적을 합한다. 이 견적의 증가량을 상품 가격으로 나눈 값이 가장 큰 상품을 한 번 사고, 다시 매긴다. 양의 증가량을 주는 상품이 없으면 기존 최저가 순서로 산다. 가격 대비 수입은 정수 교차곱으로 비교했다.

첫 환생 후 세션부터 기존 경로의 벽 돌파 세션까지 같은 시간표를 사용한다. 판마다 8~10개의 15분 세션이 있었고 세션마다 3초 간격으로 입력을 시도하고 이벤트 카드·피버·일반 P 상점·덱 선택을 사용했다. 관측 구간에서 추가 환생, 광고·미션 지급, 오프라인 정산은 넣지 않았다. 분기마다 난수 출발점과 입력 선택 규칙은 같고 이후 판과 행동은 달라질 수 있다. 수입 지표는 **과열 상한 안에서 재도달·초반 진입 보정을 더하기 전의 스와이프 P**다. 실제 목표는 종료 전 `이전 벽 + 2`에 닿는지다. 이 재생은 직전 시험보다 일찍 시작하고 P 구매가 들어가므로 성공 수는 이번 독립 기준군에서 비교한다.

코드 기준은 `ccr-balance-port` `f56129763d77b60510b977ca338a1e6ff691ff5b`의 기존 상점과 정산이다. [EconomySim.kt 상점 정책 L173–200](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/tools/economy-sim/src/main/kotlin/EconomySim.kt#L173-L200) · [Engine.kt 스와이프 지급 L1412–1436](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/main/kotlin/com/graviton94/notificationcleaner/core/Engine.kt#L1412-L1436)

## 2. 결과

| 후보 | 짝 수 | 구매 변경 | 첫 두 세션 실수입 증가 / 동일 / 감소 | 짝별 수입 변화 중앙 | 목표 도달 | 신규 / 상실 |
|---|---:|---:|---:|---:|---:|---:|
| 백업 파일당 즉시 수입 우선 | 15 | 8 | 4 / 10 / 1 | 0% | 2 → 1 | 0 / 1 |
| GB당 즉시 수입 우선 | 24 | 5 | 4 / 19 / 1 | 0% | 3 → 3 | 1 / 1 |
| ↳ 파일이 0인 판만 | 9 | 5 | 4 / 4 / 1 | 0% | 1 → 1 | 1 / 1 |

24개 기준, 파일 후보 15개, GB 후보 24개로 총 **63분기**를 재생했다. 같은 재화로 출발하되 어떤 상품을 몇 개 샀는지에 따라 남은 재화는 달라진다. [원자료 CSV](late-prestige-shop-fixed.csv)

| 프로필 · 이전 벽 | 바뀐 구매 | 첫 두 세션 스와이프 P | 종료 레벨 | 목표 판정 |
|---|---|---:|---:|---|
| 광고 3 · Lv108 | 파일 `Value` 81→82, `Offline` 67→64, `EventSlot` 1→0단계 매입 | +54.99% | 112 → 108 | 기존 성공 상실 |
| 터보 7 · Lv108 | GB `Compression` 유지, `ValueCap` 대신 `SyncValue` 한 단계 | ×6.43 | 109 → 114 | 신규 성공 |
| 터보 7 · Lv102 | GB `ValueCap` 1→0, `SyncValue` 1→2단계 매입 | 약 ×1,743 | 104 → 103 | 기존 성공 상실 |

매입이 바뀐 항목들은 함께 움직였다. 개별 상품이 레벨 차이를 만들었다고 볼 수 없다. 짧은 수입 견적에는 추가 카드 슬롯, 다음 회차 GB, 오프라인 효율처럼 수입이 나중에 나타나는 효과가 빠진다. 같은 난수에서 시작해도 강화와 덱이 달라지면 스와이프 선택도 달라진다. 이 표는 해당 구매 정책의 결과를 보여 준다.

## 3. 알림 가치 한도 분리

`ValueCap`은 `Value` 구매 상한에 단계당 10을 더한다. 이미 `backupRepeats(s, Value)`가 참인 판에서는 그 상한을 넘어 계속 살 수 있다. 이 상태에서도 클라우드 상점은 `ValueCap` 구매를 허용한다. 파일이 0인 동기화 직후 9판에 한해, 반복 조건이 참일 때 `ValueCap`만 최저가 후보에서 제외했다. 실제로 `ValueCap`을 살 수 있는 반복 상태에서 구매 전후 `Value`의 열린 상태, 다음 가격, 장착 덱 수입 견적이 같은지도 실행 중 검사했다. [Engine.kt 반복 강화 조건 L786–805](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/main/kotlin/com/graviton94/notificationcleaner/core/Engine.kt#L786-L805) · [클라우드 구매 조건 L871–891](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/main/kotlin/com/graviton94/notificationcleaner/core/Engine.kt#L871-L891)

| 대조 | 구매 변경 | 첫 두 세션 실수입 | 목표 도달 | 종료 레벨 변화 |
|---|---:|---:|---:|---:|
| 반복 가능 시 `ValueCap`만 제외 | 7/9 | 9/9 동일 | 1 → 1 | 0/9 |

광고 3·Lv107 판은 같은 결과를 내고 GB를 1,442 더 남겼다. 다른 판에서는 여유 GB로 다른 상품을 추가로 사기도 했다. 첫 두 세션 수입과 레벨만으로는 그 추가 매입의 다음 동기화 효과를 평가할 수 없다. **개선안은 반복 강화 상태에서 의미 없는 한도 구매를 추천에서 빼는 것**이다. 상한이 유효한 옛 세이브나 규칙의 회귀와 이미 산 상품의 처리 기준은 운영 변경 전에 따로 확인해야 한다. [9판 × 두 정책 원자료](late-prestige-shop-valuecap.csv)

## 4. 운영 판단과 다음 후보

운영 변경을 제안하려면 고정 재생에서 `이전 벽 + 2` 성공을 두 판 이상 새로 만들고 기존 성공을 보존해야 한다. 이 문서 §2의 두 구매 정책은 그 기준에 미달했다. 40경로 자율 재생, 90일 수입 충격, 168일 결제 순서를 다시 판정할 결과는 없다. 마지막 앱 결제 순서의 현재 기록은 기존 168일 보고 §2의 **10/32**다. [168일 원자료와 판정](paid-last-app-168.md)

다음 후보는 **통째로 새 구매 순서를 만드는 대신, 목표 레벨을 넘긴 현행 매입 조합에서 한 항목만 바꿔 보는 것**이다. 먼저 기존 성공에서 파일로 산 이벤트 슬롯을 고정한 채 `Value` 배정을 비교한다. GB는 `SyncValue` 증분만 바꾸고 `Compression`과 후속에 필요한 구입 상태를 보존한다. 목표 도달 여부와 시각, 과열 상한에 닿은 비율, 카드 발동 횟수, 다음 환생까지 남은 재화를 함께 기록한다. 이렇게 하면 구매 추천에 넣을 근거가 실제 첫 두 세션 P인지, 카드나 다음 회차까지 이어지는 효과인지 구별할 수 있다.

## 5. 재현

§1의 기준 커밋을 체크아웃하고 직전 시험의 `prepare_probe.py`로 코어의 복사본을 계측한다. `ReplayPrestigeShop.java`는 이번 관측기다. 입력은 동일한 광고·터보 두 시드다. JDK 17과 로컬 Gradle 캐시를 사용한다.

```sh
repo=/path/to/donotdisturb
probe=/tmp/dnd-prestige-shop-probe
python3 prepare_probe.py "$repo" "$probe"
"$repo/gradlew" --offline -p "$probe/tools/economy-sim" installDist
classpath="$probe/tools/economy-sim/build/install/economy-sim/lib/*"
SIM_SCREEN_ONLY=1 SIM_LIVE_RULES=1 java -Xmx2g -Djava.util.concurrent.ForkJoinPool.common.parallelism=1 \
  -cp "$classpath" ReplayPrestigeShop.java Ads:3 Spend30:7 > late-prestige-shop-fixed.csv
SIM_SCREEN_ONLY=1 SIM_LIVE_RULES=1 DND_VALUECAP_PROBE=1 java -Xmx2g -Djava.util.concurrent.ForkJoinPool.common.parallelism=1 \
  -cp "$classpath" ReplayPrestigeShop.java Ads:3 Spend30:7 > late-prestige-shop-valuecap.csv
```

`cross_day`는 원래 168일 경로의 이전 벽 돌파일, `branch_start_day`는 고정 재생 첫 세션, `target_day`는 분기에서 `벽 + 2`에 닿은 날짜다. 빈 `target_day`는 목표 미달이다. `files_bought`와 `gb_bought`는 시작 상태 대비 매입 단계 수다.
