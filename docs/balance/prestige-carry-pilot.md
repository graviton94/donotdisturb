# 후기 환생 계승 수입

기준 브랜치는 `ccr-balance-port`, 출발 커밋은 `abc1f37`이다. [docs/balance/late-growth-loop.md §3](late-growth-loop.md#3-168일-짝-비교와-적용-판정)의 후기 통합 후보에서는 마지막 28일 정체가 26/280일이었다. 모두 전날 환생으로 Lv1에서 끝난 뒤였고, 당일 강화 구매는 있었다. 이번 후보는 닫힌 회차에서 번 실제 연쇄 수입으로 기존 회차의 벽에 복귀하는 시간을 앞당긴다.

## 1. 코어 규칙

1. 닫힌 회차에서 직접 만든 후반 연쇄에 실제로 지급한 P를 기록한다. 공장 초기화나 클라우드 동기화가 재화를 지급했을 때 그 합계의 25%를 다음 회차의 계승 보너스 한도로 잡는다. 약한 회차를 바로 동기화할 때는 앞선 계승 한도의 미사용분과 새 한도 중 큰 금액만 보존한다. 현금, 오프라인 P, 행운 알림, 기존 회차 보정, 이미 받은 계승 P로 한도가 다시 커지지 않는다.
2. 새 회차에서 앱·와일드·스팸을 직접 밀어 물리 3폭발 이상을 만들면 `lead = min(이번 회차 활동 시간 ÷ 3, 직전 벽까지의 활동 시간 × 10%)`만큼 기존 재도달 곡선에서 앞당긴 지급 기준을 계산한다. 일반 지급과 후기 목표·강화 연계 지급을 먼저 적용하고, 더 빠른 기준까지 부족한 P를 계승 한도에서 차감한다.
3. 계승분은 스와이프 원래 지급 상한, 그 입력의 일반 지급 이후 **추가 3레벨**, 직전 기록 벽을 모두 넘을 수 없다. 직전 벽에 도달하면 미사용분은 정리한다. 지급액은 지갑과 회차 P에 들어간다. 평소 수입 표본, 직전 스와이프 기록, 인증번호·행운 알림과 기록 두 배의 원금에는 합산하지 않는다.

25%, 최대 시간 선행 10%, 추가 3레벨은 이번 비교용 수치다. 기존 42% 재도달 곡선에 대해 최대 10%p만 앞당기는 구조이므로, 목표 레벨에 닿는 지급 기준의 이론상 최소는 직전 활동 시간의 약 32%다. 실제 판에서는 연쇄 성공 여부, 남은 계승 한도, 스와이프 지급 상한이 이를 제한한다.

## 2. 동일 저장 고정 재생

터보 시드 4의 설치 51.18일, Lv126 공장 초기화 직전 저장을 양쪽에 사용했다. 두 가지 모두 실제 초기화부터 기존 클라우드·백업 상점 구매와 같은 입력 선택 정책을 적용했다. 기존 후기 통합 후보를 공통으로 켜고 계승만 껐다 켰다.

| 관측 | 후기 통합 후보 | 계승 추가 |
|---|---:|---:|
| 첫 앱 재구매 | 3초 | 3초 |
| 15분 레벨·밀기 | Lv75 / 102회 | Lv75 / 102회 |
| 마지막 앱 재구매, 경과 시간 | 53분 42초 | 40분 |
| Lv126 재도달, 판 활동 시간 | 51분 49초 | 53분 16초 |
| 60분 종료 레벨 | Lv127 | Lv126 |

계승 지급은 첫 15분에는 없었고, 60분 안에 한도인 약 5.39×10³⁸ P를 지급했다. 이 판에서는 마지막 앱 구매 가능 시점이 빨라졌다. 이후 덱·판과 밀기 간격이 달라져 기록 벽 시각은 오히려 1분 27초 느렸다. 빠른 재구매를 환생 재도달의 개선으로 대신 셀 수 없다.

[기준 저장과 15·60분 원자료](prestige-carry-pilot-data/)
## 3. 장기 판정

하루 4×15분, 5프로필 × 시드 1·4를 168일까지 실행했다. 기준군은 출발 커밋의 후기 통합 후보 원자료를 재사용했다. 첫 초기화·5·6티어·첫 동기화와 마지막 앱 최초 구매일은 10계정 50개 짝에서 모두 일치했다.

| 지표 | 후기 통합 후보 | 계승 추가 |
|---|---:|---:|
| 마지막 28일 누적 P 정체 | 26/280일 | 10/280일 |
| 전날 환생해 Lv1에서 끝난 날 다음의 정체 | 26/34일 | 10/38일 |
| 마지막 28일 일평균 누적 P 증가, 계정별 범위 | +0.217~+0.372자리 | +0.211~+0.297자리 |
| 마지막 앱 구매 이후 실제 10랭크 계단 구매일 | 1,049/1,050일 | 1,047/1,050일 |
| Lv124 이상 직전 벽 재도달 시간 비율 중앙값 | 42.10% | 42.02% |
| 위 벽 재도달을 관측한 종료 회차 | 428/568 | 427/566 |

**남은 정체 10일은 전부 공장 초기화와 동기화가 연달아 일어난 사례였다.** 전날 마지막 세션에 초기화로 Lv1에서 멈췄고, 다음 날 첫 15분을 다시 플레이한 뒤 이전 기록 벽 아래에서 동기화했다. 전날 초기화는 그 주기의 세 번째였고, 당시 직전 동기화 후 경과 시간은 7~7.33일이었다. 런타임은 초기화 완료 직후에도 동기화 자격과 추천 행동을 계산한다. 시뮬은 세션 끝마다 환생을 한 번만 판단하므로 최초 자격 확인을 다음 세션 말로 미뤘다.

**계승 후보는 유지하며 운영 기본값은 꺼 둔다.** 정체는 62% 줄었고 재도달 시간 비율은 유지했지만, 정체 0일 기준은 미달이다. 울트라의 168일 최고 레벨은 시드 1에서 261→234, 시드 4에서 245→223이었다. 일평균 자릿수 증가 하한은 지켰고, 후반 과금 가치를 대표할 표본으로 확대 해석하지 않는다. 계승 배율을 더 올리기 전에 세 번째 초기화 완료 직후 동기화 자격을 한 번 더 확인하는 플레이 경로와 기존 경로를 대조하는 편이 맞다. 플레이어가 따로 동기화할지 선택하고, 자격·지급·과금 규칙은 모두 코어 판정을 따른다.

[기준군 168일 원자료](late-growth-loop-data/candidate/) · [이번 짝별 요약](prestige-carry-pilot-data/after-replay.csv) · [이번 일별·환생 원자료](prestige-carry-pilot-data/)

## 4. 재현과 원본 위치

- 코어 `core/src/main/kotlin/com/graviton94/notificationcleaner/core/PrestigeRhythm.kt`의 `carryAfterPrestige`, 같은 폴더 `Engine.kt`의 `applyReplayCarry`·`afterResetRhythm`·`sync`를 본다.
- 테스트 `core/src/test/kotlin/com/graviton94/notificationcleaner/core/LateChainGoalsTest.kt`의 계승 예산, 저장 복원, 수입 표본 분리, 도전 격리와 동기화 잔액 검사를 참고한다.
- `tools/economy-sim/src/main/kotlin/RecoveryJobReplay.kt`의 `prestigeCarryReplay`가 동일 저장을, `LongGrowth.kt`의 `prestige_carry_p`가 날짜별 지급을 기록한다.
- 코어 239개 통과. 원자료의 일별·환생 CSV는 시드별 파일을 합쳐 gzip으로 묶었다. [화면 후보 계약](api-changes.md#후기-환생-계승-수입-파일럿)

```bash
./gradlew --offline -p core test
./gradlew --offline -p tools/economy-sim installDist
out=/tmp/prestige-carry-repro
mkdir -p "$out"
sim=tools/economy-sim/build/install/economy-sim/bin/economy-sim
export SIM_LIVE_RULES=1 SIM_SCREEN_ONLY=1 SIM_DECK_UPGRADE_POLICY=goal
export SIM_RULES=lateProgressionPilot=true,lateChainGoalMoves=24
SIM_DECK_SCOPE_CAPTURE_RESET_DAY=51 "$sim" deck-scope-calibration "$out/capture.csv" 53 1 Spend30:4
for minutes in 15 60; do
  "$sim" prestige-carry-replay "$out/capture-Spend30-4-reset.json" "$out/same-reset-$minutes.csv" "$minutes"
done
SIM_RULES=lateProgressionPilot=true,lateChainGoalMoves=24,prestigeCarryPilot=true \
  "$sim" long-growth "$out/with-carry" 168 2 all 4 15 Best Synergy 1,4
```
