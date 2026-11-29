# 방해 금지! v1.9 통합 개발과 운영 인계

원격 저장소 `graviton94/donotdisturb`, 작업 브랜치 `ccr-balance-port`. 화면 브랜치의 `7a37eca`와 추가 인계 `15ed0ed`를 병합했다. 구현 `8bbee1c`, 화면·조회 진단 보정 `9bc9d82`다. 가이드 문서는 **docs/prompts/lead-session-v1.9.md**, 새 운영 절차는 3절 7~8번에서 확인했다. Android 앱 ID는 `io.github.graviton94.donotdisturb`다. Play 상품 11개의 ID·원화 가격·설명 구성과 SaveCodec 버전 1을 유지했다.

## 판정

| 항목 | 이전 | 목표 | v1.9 |
|---|---|---|---|
| 기본 경제 | 화면 기준 16/16 | 동일한 화면 행동 기준 유지 | **16/16**, 역전·동률 **0/32**. 진행·연쇄·해금 3 CSV 일치 |
| 장기 성장 UI | 코어 필드까지 연결 | 업적·미션 청구, 다음 강화와 보상 분치 보기 | 라이트·다크 Chromium 통과 |
| 요일 순위 L1 | 요일별 판과 점수만 제공 | UTC 당일 최고 1개씩 주 7개 합계, 계정별 정산, 가린 이름·칭호 | 화면·Android·Functions·규칙 연결. 운영 전환 기준 2026-12-07 UTC |
| 시즌 교환소 | 기본 8종, 148조각 | 터짐·궤적·소리·배경, 4주 4종, 이전 시즌 상시 | 시즌 3개·12종, 시즌당 52조각·보관함 60조각. 경제 수입 변동 없음 |
| 3년 말 마지막 28일 정체 | 22일 | 분산 지급, 평균 ≥0.13자리/일 | **0일**, 평균 **+0.17133자리/일** |
| 후속 이벤트 비교 | 이벤트군 1/32 역전·동률 | 0/32, 종료 반동 안정 | **보류**. 신규 실험 8/32, 같은 코어의 무이벤트 3/32 |
| 원격 설정 | 기본 JSON 게시 완료 | Actions 검증·게시·직전 값 복원 | 운영 작업과 단위 테스트 추가. 운영 템플릿 변경 이력 0 |
| KPI | SQL 12개·로컬 러너 | 자동 경보와 실제 조회 | 기존 계정 인증 완료. 조회 가능한 Analytics 데이터 세트 0개, IAM 적용 후 재조회 |

무과금·광고·월간·터보·울트라 마지막 앱 중앙값은 각각 71.25 / 54.00 / 44.67 / 28.00 / 16.00일이다. 광고 가속 1.319배, 무과금 오프라인 몫 46.00%, 해금 공백 중앙 6.00일·최악 8.99일이다. 무과금 첫 6티어 중앙 28.00422일은 ±0.1일 기준으로 통과했다. 최악 시드 34.50일 위험은 유지한다. [16개 출시 판정](launch-v19-data/release/verdict.md) · [바이트 대조](launch-v19-data/release/baseline-cmp.tsv)

## 화면, 시즌, 주간 도전

| 화면 | 원본 및 결과 |
|---|---|
| 업적 | 등급·다음 달성 수·진척과 청구 직전 분치/금액을 표시한다. [2× 전후](../design/v1.9/compare-ach.webp) |
| 출석·성장 미션 | 일·주 목표, 보상과 적립금을 표시한다. [2× 전후](../design/v1.9/compare-attend.webp) · [미션 라이트](../design/v1.9/light-growth-missions.webp) · [미션 다크](../design/v1.9/dark-growth-missions.webp) |
| 강화 | 다음 단계·필요 P·알림당 가산을 표기하고 수치가 길면 줄을 넘긴다. [2× 전후](../design/v1.9/compare-up.webp) |
| 초기화·동기화 | 파일·GB 큰 수 견적과 유효 활성 시간을 기존 시트에서 읽는다. [2× 전후](../design/v1.9/compare-reset.webp) |
| 일일 도전 | 오늘 규칙·제한·당일 최고·주간 상위권의 가린 이름과 칭호를 표시한다. [2× 전후](../design/v1.9/compare-chal.webp) |
| 조각 교환소 | 이번·기본·지난 시즌, 등급, 착용 미리 보기·획득 축하를 보여 준다. [2× 전후](../design/v1.9/compare-cos.webp) |

각 그림의 왼쪽은 전, 오른쪽은 후다. 위가 라이트, 아래가 다크다. 화면 원본은 [game.tpl.html](../../tools/game-page/game.tpl.html), 한국어 문구는 [ko.json](../../tools/game-page/i18n/ko.json)과 [변경 키·원문 TSV](launch-v19-data/screen-ko-keys.tsv)다. 화면 입력 검증은 [leadtest.js](../../tools/game-page/leadtest.js)다.

[가린 이름과 칭호](../design/v1.9/dark-rank.webp) · [도전 결과](../design/v1.9/light-challenge-result.webp) · [판 미리 보기](../design/v1.9/light-cos-board.webp) · [전설 획득](../design/v1.9/dark-cos-acquired.webp)

요일 도전은 하루 2회, 유효 완주당 1조각, 최대 1,000점이다. 날짜별 최고만 더하고 동률은 참여일 수, 내림차순 일별 점수, 주별 가명 순으로 푼다. 새 리그는 2026-12-07 00:00 UTC를 기술 전환일로 잡았다. 이전 주 L0 결과는 계속 받는다. 날짜 전에는 새 앱·Callable·보안 규칙 배포가 함께 끝나야 한다. 새 점수는 당일 같은 로그인 계정에서 대기 전송할 수 있다. 주간 공개 점수에는 실제 이름이나 UID를 넣지 않는다. 서버는 등록 가능한 칭호 ID만 받아들이며, 점수는 클라이언트 코어 계산을 범위·인증·일별 시도로 검증한다. 경쟁 점수가 커지면 서버 재현 검증과 App Check가 추가 검수 대상이다. [WebSession 및 L1 계약](api-changes.md#v19-도전-l1-순위-정산과-칭호)

| 시즌 | 일반 10조각 | 일반 12조각 | 희귀 14조각 | 전설 16조각 |
|---|---|---|---|---|
| 1 | 픽셀 팝 `pixel_burst` | 타자기 `type_keys` | 퇴근 전 사무실 `office_desk` | 불꽃놀이 `firework_burst` |
| 2 | 8비트 `pixel_tones` | 별빛 꼬리 `starlight_trail` | 우주 정거장 `space_station` | 번개 `lightning_burst` |
| 3 | 뽁뽁이 `bubble_wrap` | 프리즘 잔상 `prism_trail` | 깊은 바닷속 `deep_sea` | 하트 폭죽 `heart_burst` |

동일 종류당 1개 장착이다. 터짐은 입자 모양, 스와이프는 궤적, 소리는 다중 음향, 배경은 레이어와 판 움직임이 바뀐다. 전설 터짐은 링·광선을 얹고 획득 축하 입자가 더 많다. 동작 줄이기에서는 움직임을 제한한다. 시즌당 52조각은 고정이고, 시즌이 끝나면 2조각씩 오른 60조각에 상시 판매한다. 3개 세트가 공개된 뒤에는 대표 시즌을 28일마다 다시 바꾼다.

기본 8개 148조각을 가진 뒤 시즌 물건을 살 수 있게 해서 원래 기본 수집 속도를 유지했다. 무과금 참가 보상 기준의 4주 / 12주 중앙 조각은 로그인 주 5회 **40 / 113**, 매일 도전 **48 / 137**이었다. 한 시즌 52조각은 주 5회 4주 획득량의 130%, 매일 플레이 획득량의 108%다. 시즌 보관 비용은 뒤늦게 사도 구매 기회를 보장하면서 8조각 차이를 둔다. 기존 4~5일 첫 교환과 12주 이상 기본 완성 목표를 유지한다. 상위 순위·추가 도전을 하는 유저의 수급은 별도로 봐야 한다. [조각 수급 원자료](launch-v17-data/live-ops/pieces.csv) · [시즌 카탈로그 코어](../../core/src/main/kotlin/com/graviton94/notificationcleaner/core/Cosmetics.kt)

## 장기 성장 정산

설치 84일 이후이며 최고 Lv124 이상에서만 새 규칙이 시작된다. 일반판에서 스와이프로 받은 유효 P 중 `floor(P×80/1000)`를 계정 적립금에 보관한다. UTC 날짜당 첫 유효 수동 스와이프에 이전 적립금의 `floor(reserve/5)`를 돌려준다. 나머지는 지갑에 들어간다. 오프라인·도전·미리 보기·자동 입력은 오늘분 인출을 시작하지 않는다. 판 점수와 레벨 판정의 P는 기존을 유지한다. 적립금과 인출일은 초기화·동기화·저장 이후에도 유지한다. 이는 이미 번 P의 지갑 반영 시각을 바꾸는 공식이다.

| 무과금 시드 1, 하루 15분 | v1.8 | v1.9 |
|---|---:|---:|
| 365일 최고 Lv / 누적 P 자릿수 | 240 / 81 | 223 / 76 |
| 365일 마지막 28일 일평균 증가 / 정체 | +0.18498 / 20일 | +0.25833 / 0일 |
| 1,095일 최고 Lv / 누적 P 자릿수 | 527 / 183 | 512 / 178 |
| 1,095일 마지막 28일 일평균 증가 / 정체 | +0.19149 / 22일 | +0.17133 / 0일 |
| 1,095일 마지막 28일 한 자릿수 증가 최대 공백 | 14일 | 15일 |
| 1,095일 전체 유효 초기화 / 동기화 | 787 / 252 | 783 / 252 |
| 1,095일 마지막 28일 초기화 활성 p50 / p90 | 15 / 30분 | 15 / 30분 |
| 1,095일 마지막 28일 동기화 활성 p50 / p90 | 60 / 60분 | 60 / 60분 |
| 1,095일 관측 최고 앱 강화 | 1,520 | 1,507 |

정체는 일별 누적 P 증가가 0.001자리 미만인 날이다. 성장 분산의 대가로 3년 끝 누적 P가 다섯 자리 작아졌다. 매일의 작은 지갑 이득과 매일 자릿수 갱신은 서로 다른 지표다. 한 무과금 시드의 중간 730일 마지막 28일에는 정체가 6일이었다. 출시 후에는 적립 수령률·장기 월간/광고 격차와 환생 주기 분포를 함께 본다. [1,095일 일별 CSV](launch-v19-data/long-light/Free-1.daily.csv.gz) · [시점](launch-v19-data/long-light/checkpoints.csv) · [환생](launch-v19-data/long-light/cadence.csv)

## 후속 이벤트

장기 보너스는 순위·회차 레벨 판정에서 분리하고 잠정 스와이프 P의 최대 2.5%로 제한해 적립했다. 168일·시드 1, 하루 4×15분으로 다섯 프로필을 같은 일정에서 대조했다. 이벤트 전후 증가와 반동은 동일 시점의 누적 P 로그 격차 변화다.

| 후보 | 실제 보상 프로필 | 해당 주 상대 변화 | 끝난 뒤 7일 반동 | 종료 뒤 신규 적립 |
|---|---:|---:|---:|---:|
| 정리 릴레이 | 5/5 | 0.000~+6.904자리 | −2.395~+2.082자리 | 0 |
| 고요한 알림창 | 5/5 | −0.591~+2.745자리 | −4.902~+0.435자리 | 0 |
| 다섯 색 책상 | 1/5 | −0.908~+2.906자리 | −4.264~−0.505자리 | 0 |
| 낙하 연쇄 실험실 | 5/5 | −1.133~+2.803자리 | −1.991~−0.396자리 | 0 |

창 종료와 다음 주까지 총 8시점의 인접 조합 32개를 셌다. 무이벤트 3개와 실험군 8개 모두 광고가 월간을 앞선 사례다. 첫 릴레이 종료에서 실험군이 +4.694자리, 마지막 168일에도 +2.168자리 앞섰다. 적은 P라도 구매·환생 시각이 달라져 영향을 줄인 실험이 목표에 들지 못했다. 네 개 모두 운영 허용 목록에서 보류한다. 이어서 후보를 독립 창에 놓고 초기화·동기화 동일 일정 대조를 병행하는 편이 원인 분리에 적합하다. 이벤트 보상 축을 조각으로 바꾸는 선택은 효과 의미 변경이므로 별도 승인 후 검증한다. 운영 창은 승인된 연쇄 주간 1000‰와 조건부 복귀 정산 주말을 유지한다. [짝 비교](launch-v19-data/events/event-pairs.csv) · [인접 비교](launch-v19-data/events/event-order.csv) · [운영표와 입력 원본](live-calendar.md)

## 검증 및 재현

```bash
./gradlew -p core test
python3 -m unittest discover -s functions
python3 -m unittest discover -s tools/ops
python3 tools/game-page/build.py
./gradlew -p core run --args="serve 8765 ../app/src/main/assets/game"
node tools/game-page/leadtest.js /tmp/dnd-v19-screen
```

```bash
./gradlew -p tools/economy-sim installDist
sim=tools/economy-sim/build/install/economy-sim/bin/economy-sim
export SIM_SCREEN_ONLY=1
trial="$(mktemp -d)"
"$sim" launch-v1 "$trial/release" 84 8 all Best
python3 tools/economy-sim/launch-v1-summary.py "$trial/release/seeds.csv" --release
"$sim" long-growth "$trial/long" 1095 1 Free 1 15
"$sim" long-growth "$trial/event-control" 168 1 all
SIM_LIVE_TUNING="$(cat docs/balance/launch-v18-data/event-schedule.json)" \
  "$sim" long-growth "$trial/event-reserve" 168 1 all
python3 tools/economy-sim/long-growth-summary.py "$trial/event-control" "$trial/events" --treatment "$trial/event-reserve"
```

Kotlin 코어 121개, Functions 순위 합산 2개, Remote Config 검증·복원 2개 통과. 합성 BigQuery 응답으로 12개 쿼리 호출 및 권한·보고 형식을 점검했다. 별도 승인 없이 운영 환경에 값을 게시하거나 배포하지 않도록 Actions 경로를 결정했다. GitHub에서 기존 배포 계정 인증까지 진행했으며 BigQuery에 보이는 Analytics 데이터 세트가 0개여서 SQL에 진입하지 못했다. 해당 프로젝트와 Analytics 데이터 세트에 기존 배포 계정 권한을 연결한 뒤 다시 확인한다. [권한 및 집계 원본](live-kpi.md#v19-자동-실행-및-계측) · [Remote Config 원본](remote-tuning.md#v19-게시와-복원)


[회귀 실행 목록](launch-v19-data/browser-regression.tsv). 브라우저에서 기존 패널·상점·환생·도감·꾸미기·가이드·메타·플레이·렌더·테마·설정·이벤트·큰 수 13개 스크립트의 주요 검사를 통과했다. 일부 기존 스크립트에서 리소스 404 경고가 출력됐다. 스크립트 실패나 JavaScript 예외는 없었다. 수동 정리 후 백그라운드 전환에서 실제 브라우저 이벤트의 활성·오프라인·잘린 P 세 필드를 확인했다. 전용 화면 시나리오는 라이트·다크 모두 성장 보상, L1, 가린 이름·칭호, 배경 미리 보기, 불꽃놀이 교환·장착을 확인했다.

최종 코드 `9bc9d82`의 Android 빌드·린트·에뮬레이터 스모크가 모두 통과했다. 최초 통합 코드에서도 같은 CI가 통과했다. 운영 Firebase L1의 배포와 실제 계정 기록은 다음 배포 검수 항목이다.

[Functions 검증](https://github.com/graviton94/donotdisturb/actions/runs/46210048635) · [Remote Config 검증](https://github.com/graviton94/donotdisturb/actions/runs/46210048611) · [Android 빌드·스모크](https://github.com/graviton94/donotdisturb/actions/runs/46210762992) · [BigQuery 실데이터 점검](https://github.com/graviton94/donotdisturb/actions/runs/46210762987)
