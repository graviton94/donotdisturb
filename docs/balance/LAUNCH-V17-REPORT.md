# 방해 금지! 출시 운영 밸런스 v1.7

브랜치 `ccr-balance-port` · 화면 병합 `67e5861`(`4092ae4`, 주간 UTC·참가 ID 수정 `07634e0` 포함) · 구현 `fa1caca` · 확정 코어 `d5aa36f` · 패키지 `io.github.graviton94.donotdisturb`. Play 상품 ID 11개, 원화 가격과 패스 구성은 그대로다. [v1.7 지시서](../prompts/balance-session-v1.7.md) · [상품 원본](../../tools/play/products.json)

## 출시 판정

사용자 확정은 v1.6 기본 경제 **출시 통과(화면 기준) 16/16**, 첫 60분 미달은 출시와 분리, 첫 출시 이벤트는 **연쇄 주간 1000‰**, 아시아권 주간 보류다. 실제 화면의 다음 목표 칩·레벨업 알림·도감·미션 노출은 첫 주 실측으로 평가한다. [v1.6 판정](LAUNCH-V16-REPORT.md) · [승인 근거](../bible/11-decision-log.md)

v1.7 기본값을 실제 화면에서 가능한 행동으로 5프로필 × 8시드 × 84일 재검증했다. 진행·연쇄·해금 공백 CSV가 v1.6과 바이트 단위로 일치했다. **출시 통과(화면 기준) 16/16**을 유지한다. 무과금 마지막 앱 71.25일, 광고 54.00일, 월간 44.67일, 터보 28.00일, 울트라 16.00일이며 광고 가속 1.319배, 인접 단계 역전·동률 0/32다. [재검증 판정](launch-v17-data/operating/verdict.md) · [84일 시드 원자료](launch-v17-data/operating/seeds.csv)

## 1. 주간 계정 검증

| 상황 | 결과 |
|---|---|
| UTC ISO 주 마감과 참가 구간 ID | 월요일 00:10 UTC, `participant` |
| 같은 계정·주 재전송 또는 다른 리그 | 추가 지급 0. 정산 조회 키는 `YYYY-Www-L0`, 코어 원장은 `UTC 주 × 세이브의 계정 지문`이다. |
| A를 로그아웃한 뒤 A 응답이 도착 | 지급 거절. 활성 세션과 조회에 사용한 인증 계정이 일치할 때만 처리한다. |
| A 세이브를 쥔 같은 기기에서 B 로그인 | 바인딩 거절. B 세이브를 열면 같은 주라도 B 자신의 보상을 한 번 받는다. |
| A 세이브 재실행·구버전 L0 영수증 | A 재전송을 계속 거절한다. |

화면 호스트의 `signOut()`은 현재 세이브를 그대로 둔다. 순위판 ID만으로는 세이브 소유 계정과 지연 응답을 식별할 수 없다. 코어의 `bindWeeklyAccount`와 조회 직전의 `accountUid`를 호스트가 같이 전달하는 계약을 추가했다. 기존 `rankResult`는 결과 조회를 처리하며 지급 호출은 호스트 통합 지점이다. 같은 기기 전환은 A/B 세이브와 늦은 응답을 코어 테스트에서 검증했다. 기기 여러 대에서 동시 수령하는 경우의 최종 권위는 서버 원장과 클라우드 저장 트랜잭션이다. [화면·서버 계약](api-changes.md#v17-조각-교환소와-계정별-주간-지급) · [원본 LaunchOperationsTest.kt](../../core/src/test/kotlin/com/graviton94/notificationcleaner/core/LaunchOperationsTest.kt)

## 2. 조각 교환소

화면 기준 무과금 8시드, 매일 4×15분의 일반 플레이에서 실제 업적과 보유 도감을 기록했다. 도감 버튼 연결, 주간 정산 연결을 가정했다. 도전은 Lv11 이후 주 3·5·7회, 해당 날짜에 60초 판을 4.5초 간격으로 최대 1회 진행하고 실제 점수와 기록 보상을 계산했다. 로그인 코호트는 **참가 1조각만** 다음 주에 받고, 12주차 마감은 84일 관측 뒤다. 실사용 참가율·순위 분포는 라이브에서 본다. [수급 원자료 pieces.csv](launch-v17-data/live-ops/pieces.csv) · [LiveOperationsAudit.kt](../../tools/economy-sim/src/main/kotlin/LiveOperationsAudit.kt)

| 무과금 사용 방식 | 1주 획득 중앙 | 4주 업적/도감/도전/주간 = 합계 | 12주 업적/도감/도전/주간 = 합계 | 첫 교환 / 12주 보유 |
|---|---:|---:|---:|---:|
| 게스트 주 3회 | 11 | 9+6+14+0 = 29 | 16+24+38+0 = 78 | 4~5일 / 5종 |
| 로그인 주 3회 | 11 | 9+6+14+3 = 32 | 16+24+38+11 = 89 | 4~5일 / 6종 |
| 로그인 주 5회 | 13 | 9+6+22+3 = 40 | 16+24+62+11 = 113 | 4~5일 / 7종 |
| 로그인 매일 1회 | 15 | 9+6+30+3 = 48 | 16+24+86+11 = 137 | 4~5일 / 7종 |

첫 교환은 7일 안, 참가 구간의 하루 도전 1회 수집은 12주를 넘도록 가격을 정했다. 4주에 주 5회 플레이어가 세 종류를 고를 수 있고, 매일 1회면 네 종류의 첫 가격대를 모두 감당한다. 상위 순위나 하루 여러 번 도전으로 같은 기간에 더 모을 수 있다.

| ID / 표시 키 | 종류 | 조각 | 로그인 주 5회 4주 / 12주 수급 대비 | 가격 역할 |
|---|---|---:|---:|---|
| `mint_shade` / `#cos_mint_shade` | 알림창 테마 | 8 | 20.0% / 7.1% | 첫 주 기본 테마 |
| `paper_card` / `#cos_paper_card` | 카드 | 10 | 25.0% / 8.8% | 두 번째 외형 종류 |
| `quiet_keeper` / `#cos_quiet_keeper` | 칭호 | 12 | 30.0% / 10.6% | 4주 수급으로 세 번째 종류 |
| `lime_chain` / `#cos_lime_chain` | 연쇄 색 | 14 | 35.0% / 12.4% | 초급 네 종류 합계 44 |
| `midnight_shade` / `#cos_midnight_shade` | 알림창 테마 | 18 | 45.0% / 15.9% | 첫 테마를 보유한 뒤 선택 |
| `glass_card` / `#cos_glass_card` | 카드 | 22 | 55.0% / 19.5% | 주 3회 참여층의 12주 목표 |
| `night_curator` / `#cos_night_curator` | 칭호 | 28 | 70.0% / 24.8% | 주 5회 참여층의 수집 목표 |
| `violet_chain` / `#cos_violet_chain` | 연쇄 색 | 36 | 90.0% / 31.9% | 12주 이후 마지막 수집 구간 |
| 전체 | 8종 | **148** | 370.0% / 131.0% | 매일 1회·참가 보상도 12주 수급 137 미만 |

보상과 교환은 조각·보유 ID·종류별 장착 ID를 저장한다. 실물 상품 가격과 보상형 광고 경로가 바뀌는 재화는 없다. 같은 판·스와이프에서 구매·장착 전후 지급 P와 비트를 비교했고, 1회 소유·차감·저장 복원·환생 보존을 테스트했다. [카탈로그 Cosmetics.kt](../../core/src/main/kotlin/com/graviton94/notificationcleaner/core/Cosmetics.kt) · [화면 계약](api-changes.md#v17-조각-교환소와-계정별-주간-지급)

## 3. 초반 원격 설정과 KPI

첫 회차가 새로 열릴 때 **메모의 첫 강화(강화 Lv1→2)** 배율을 확정한다. 이 구매에만 `max(1, floor((기본 강화가 × 배율 + 500)/1000))`을 쓰고 기존 앱 할인은 그 뒤 계산한다. 기본 1000‰는 62 P, 실험 990‰는 61 P다. 이미 시작한 회차와 저장의 배율은 갱신 뒤에도 고정한다. Firebase 실험값은 처음 상태를 조회하기 전에 전달한다. 현재 Android는 이전 실행의 활성 캐시만 즉시 적용하므로, 첫 설치에 실험군을 배정하려면 호스트가 첫 상태 조회 전에 제한 시간 안에서 새 값을 가져오는 연결이 필요하다. 초기화·GB 동기화 이후에는 기본 강화 가격을 쓰고 최초 배율은 분석에 남긴다.

`975‰`에서 10~30분 p90은 449.5→376.5초였으나 84일 기준은 12/16이었다. 무과금 마지막 앱 68.75일, 월간 46.00일, 최악 공백 12.66일, 광고 가속 1.239배로 미달했다. 첫 60분 수치만 보고 배율을 크게 내릴 수 없는 이유다. [초반 후보 집계](launch-v17-data/opening-gaps.csv) · [975‰ 전체 판정](launch-v17-data/upgrade-975/verdict.md)

| 키 | 배율·범위 | 첫 10분 / 10~30분 p90 | 84일 출시 기준 |
|---|---|---:|---:|
| `openingUpgradeScalePermille` 상한·기본 | 1000‰ · 메모 첫 강화 62 P | 100 / 449.5초 | **16/16**, 역전 0/32 |
| `openingUpgradeScalePermille` 하한 | 990‰ · 메모 첫 강화 61 P | 95.5 / 449.5초 | **16/16**, 역전 0/32 |

두 값만 허용한다. 990‰ 대조에서도 광고 가속 **1.319배**, 월간 **44.67일**, 공백 **8.99일**이다. 마지막 앱 중앙은 다섯 프로필에서 기준선과 같다. 울트라 시드 1의 마지막 앱은 19.00→16.00일이었다. 시험 도중 가격을 다시 선택할 수 없게 첫 상태 조회에 값을 고정한다. 첫 10분의 4.5초 개선은 제한적이고 목표 60초에는 미달이다. 10~30분 목표는 화면 실측에서 이어서 본다. [990‰ 전체 판정](launch-v17-data/memo-1-990/verdict.md) · [990‰ 진행 원자료](launch-v17-data/memo-1-990/seeds.csv) · [두 구간 원자료](launch-v17-data/opening-gaps.csv)

| 탈락 범위 | 판정 | 대표 미달 |
|---|---:|---|
| 티어 1~2, 강화 단계 1~24 · 980‰ | 14/16 | 월간 46.17일, 공백 10.00일 |
| 같은 범위 · 998‰ | 13/16 | 월간 47.50일, 공백 9.18일, 단계 역전 1/32 |
| 같은 범위 · 999‰ | 13/16 | 무과금 마지막 68.75일, 오프라인 53.03%, 광고 1.165배 |
| 티어 1, 강화 단계 1~9 · 990‰ | 14/16 | 월간 47.00일, 광고 1.217배 |
| 같은 범위 · 995‰ | 13/16 | 무과금 마지막 69.67일, 광고 1.181배, 역전 1/32 |
| 시계 Lv1→2 · 950‰ | 15/16 | 무과금 오프라인 51.59% |

티어 1~2 990‰와 티어 1의 980‰는 이미 발생한 최악 공백 11.00일과 16.67일 때문에 각각 30/40, 20/40에서 종료했다. 여러 시드의 구매·레벨업 경로가 첫 회차에서 달라졌다. 좁은 후보는 첫 초기화 직후의 정규화 세이브 해시·정확한 시간·수동 연쇄를 짝 비교해 선별했다. 메모 한 단계의 첫 초기화 체크포인트는 37/40이 일치했고, 이어 40개 캠페인 판정을 수행했다. [초기화 대조](launch-v17-data/opening-prefix-comparison.csv) · [넓은 990‰ 선별](launch-v17-data/upgrade-990-partial.csv) · [낮은 티어 980‰ 선별](launch-v17-data/starter-980-partial.csv)

BigQuery SQL은 D1/D7/D30 `retention.sql`, 가이드 `ftue-funnel.sql`, 첫 구매 `first-purchase.sql`, 보상형 광고 `rewarded-ads.sql`, 세션 `sessions.sql`, 초기 진전 `opening-gaps.sql`, 물리 폭발 `physical-chains.sql`, 첫 6티어·해금 공백 `progression-risk.sql`이다. SQLGlot BigQuery 문법 파싱과 합성 GA4 이벤트/결과 검증을 8개 모두 통과했다. 실제 Firebase 데이터 연결 뒤 현장 값을 산출한다. [쿼리 목록·결과 열·경보 대응](kpi-sql/README.md) · [계측 계약](live-kpi.md#v17-bigquery)

첫 주 진전 간격은 종료·체크포인트 요약으로 연결한 누적 게임 전경 시간이다. 0~10분 p90 60초·10~30분 p90 180초를 초과하고 각 구간을 끝까지 관측한 설치가 300명 이상이면 경보를 낸다. 보고 결과에 전체 코호트와 구간 관측 수를 함께 넣는다. 0~10분은 첫 가이드와 구매 이탈을 먼저 분리한다. 메모 첫 강화에서 기다리는 것이 확인되면 검증 하한 990‰를 신규 설치 일부에 시험한다. 10~30분만 느린 경우는 1000‰를 유지한다. 메모 첫 강화 대조에서 10~30분 p90은 같았다. `level_up`과 `app_first_buy`의 `session_id`·`foreground_elapsed_ms`, 일반 수동 전수 중 독립 표집한 `chain`, 위험 추적용 `content_unlock`이 연결에 필요하다. [초반 쿼리](kpi-sql/opening-gaps.sql) · [첫 주 대응표](kpi-sql/README.md#첫-주-경보-대응)

## 4. 무과금 최악 시드

| 추적 | 현재 운영 | 해금 배치 대조 |
|---|---:|---:|
| 시드 5 Lv72 진입 | 22.33일 | 22.33일 |
| 두 번째 이벤트 슬롯 해금 | 19회 초기화, 26.01일 | 18회 초기화, 22.51일 |
| 첫 6티어 쿠빵 | **34.50일** | 25.00일 |
| 최장 해금 공백 | **8.99일** · 두 번째 이벤트 슬롯 → 메이버 | **12.33일** · 위잿 → 라잉 |

시드 5는 Lv72에 8시드 중앙 22.75일보다 일찍 들어왔다. 쿠빵 가격을 감당하는 데 **12.17일**을 더 썼다. 다른 7시드의 해금→구매 중앙은 **2.00일**이다. 쿠빵 정가는 364,875,681,687,401,728,134,976,109 P였다. 구매 전 23~34일 종료 지갑의 최대는 29일의 정가 대비 **6.05%**였다. 정가는 하루 종료 지갑을 비교하는 기준이며 구매가 발생한 순간의 지갑은 별도다. 시드 5는 정체 초기화 규칙에 따라 26.01·29.18·32.51일에 Lv72에서 다시 시작했다. 그때 초기화 가산 평가 배율은 1.0215·1.0281·1.0007이었다. 27~34일 표시 주기의 물리 3폭발은 43.84%, 나머지 시드 중앙 45.34%, 파동은 시드 5에서 96회(다른 시드 93~96회)였다. 낮은 연쇄 빈도 하나로 12일 대기를 설명하기 어려우며, Lv72 뒤 가격과 환생으로 지갑이 여러 번 재시작한 것이 주요 원인이다. 8.99일은 26.01042일 슬롯이 열리고 메이버가 열리는 35.00002일까지다. 쿠빵 **구매** 대기는 별도 지표다. [구매·레벨 원자료](launch-v17-data/live-ops/gates.csv) · [시드별 일일 판](launch-v17-data/live-ops/daily.csv) · [시드별 초기화](launch-v17-data/live-ops/prestige.csv)

슬롯을 앞당긴 대조는 해당 시드의 첫 구매를 앞당겼지만 공백을 9.1일 밖으로 옮겼다. 운영 해금 배치 19회를 유지한다. 실측에서 무과금 첫 6티어 중앙 28.1일, 34.50일 초과·미구매 10%, Lv76 전 최대 공백 p90 9.1일을 넘기면 조사한다. 표본·성숙 기간 조건은 쿼리에 표시했다. [18회 대조](launch-v17-data/slot18-seed5/unlocks.csv) · [19회 재생](launch-v17-data/slot19-seed5/unlocks.csv) · [진행 위험 쿼리](kpi-sql/progression-risk.sql)

## 5. 이벤트 2호와 8주 운영

아시아권 주간 대신 **복귀 정산 주말**(`return_weekend`)을 두 번째 콘텐츠 팩으로 설계했다. 최대 48시간 동안 최고 Lv124 이상인 계정의 복귀 정산 기본 효율을 9%에서 10%로 올린다. 판·환생 보상·광고 및 패스 배율은 기존 규칙을 쓴다. 기존 +1%p 원격 효율과 겹친 경우 최종 기본 효율은 10%다. 복귀 시각이 UTC 창에 들어갈 때 적용한다. 기존 과열 상한을 적용한 지급액과 동일 정산의 일반 지급액 차이를 `liveEventExtraP`로 노출한다.

22~28일 연쇄 주간이 첫 출시 이벤트다. 복귀 정산 주말은 55~56일의 후속 운영 후보이며 Lv124에 도달한 코호트부터 관측한다. 84일 대조는 **16/16**, 과금 단계 역전·동률 **0/32**, 월간 **44.67일**, 최악 해금 공백 **8.99일**, 광고 가속 **1.319배**다. 초기 해금 구간이 끝난 계정에 한정해 운영한다. [전체 판정](launch-v17-data/return-weekend/verdict.md) · [8주 운영표](live-calendar.md)

실제 지급은 같은 시드 2개씩을 63일까지 플레이해 따로 계측했다. 55~56일의 추가 지급 47회 중 광고 4·월간 11·터보 16·울트라 16회였고 무과금 표본 두 개는 아직 Lv124 미만이었다. 다음 주 직접 추가는 전부 0이다.

| 프로필 · 시드 1~2 | 실현 추가 P / 50~56일 오프라인 P | 활성 주 총 P 짝 차이 Δlog₁₀ 범위 | 다음 주 총 P 짝 차이 Δlog₁₀ 범위 |
|---|---:|---:|---:|
| 무과금 | 0% | 0 | 0 |
| 광고 | 0.33~0.39% | −0.018~+0.000 | −1.804~+0.136 |
| 월간 | 1.56~2.75% | −0.759~+0.010 | 0~+0.194 |
| 터보 | 1.09~1.45% | +0.008~+0.009 | 0 |
| 울트라 | 1.39~1.80% | +0.009~+0.010 | 0 |

P 짝 차이는 같은 주의 활성+오프라인 지급 총량으로 계산했다. 이벤트의 직접 지급은 모두 양수이며, 보너스 뒤 플레이어의 재등반 경로가 달라져 주간 합계는 양방향으로 움직였다. 특히 광고 시드 2의 다음 주 −1.804자리와 최고 레벨 −6은 후속 소규모 운영에서 추적한다. 출시는 연쇄 주간만 사용한다. [이벤트 짝 비교](launch-v17-data/return-weekend-pairs.csv) · [지급 횟수 원자료](launch-v17-data/return-weekend-effect/weeks.csv)

## 6. 한국어 문구와 화면 인계

| 키 | 한국어 |
|---|---|
| `#cos_exchange` | 조각 교환소 |
| `#cos_owned` | 보유 |
| `#cos_equip` | 장착 |
| `#cos_equipped` | 장착 중 |
| `#cos_cost` | 조각 {0}개 |
| `#cos_mint_shade` | 민트 알림창 |
| `#cos_paper_card` | 종이 알림 카드 |
| `#cos_quiet_keeper` | 고요 관리자 |
| `#cos_lime_chain` | 라임 연쇄 |
| `#cos_midnight_shade` | 자정 알림창 |
| `#cos_glass_card` | 유리 알림 카드 |
| `#cos_night_curator` | 심야 큐레이터 |
| `#cos_violet_chain` | 보라 연쇄 |
| `#event_return_weekend` | 복귀 정산 주말 |
| `#event_return_weekend_rule` | 최고 Lv124부터 복귀 기본 효율 10% |
| `#event_return_extra` | 주말 복귀 추가 {0} P |

`panel().cosmetics`, `buyCosmetic`, `equipCosmetic`, `snapshot().cosmeticLoadout`을 붙인다. 화면은 ID별 색·테마·연출을 그린다. 네이티브는 주간 UID 경계 계약과 저장을 연결한다. 기존 화면 병합에서 바뀐 한국어는 별도 TSV에 있다. [화면 계약 원본](api-changes.md) · [병합 문구 목록](launch-v17-data/screen-ko-keys.tsv) · [화면 한국어 원본](../../tools/game-page/i18n/ko.json)


## 검증·남은 연결

코어 테스트 111개를 통과했다. 확정 코어에서 울트라 시드 1의 990‰ 캠페인을 다시 실행했고 보관한 대조 행과 일치했다. 조각 보유·장착과 주간 원장은 저장 버전 1의 기본값을 유지한다. 기본 경제와 출시 이벤트는 승인대로 두고, 990‰는 메모 첫 강화에 의한 대기가 관측될 때만 신규 코호트에 시험한다. 첫 60분은 별도 운영 지표다. 실제 Firebase 쿼리 결과, 첫 설치 원격 설정 전달, 꾸미기 화면 장착 렌더링, 계정별 네이티브 지급을 화면·플랫폼이 연결한다. [확정 코어 Android CI](https://github.com/graviton94/donotdisturb/actions/runs/46162806674)

## 재현

JDK 17에서 실행한다. 배포본은 다른 Gradle 실행과 분리된 위치에 복사한다.

```bash
./gradlew -p core test
./gradlew -p tools/economy-sim installDist
trial="$(mktemp -d)"
cp -a tools/economy-sim/build/install/economy-sim "$trial/runner"
sim="$trial/runner/bin/economy-sim"
export SIM_SCREEN_ONLY=1
export JAVA_OPTS="-Xms256m -Xmx2g"

"$sim" launch-v1 "$trial/operating" 84 8 all Best
python3 tools/economy-sim/launch-v1-summary.py "$trial/operating/seeds.csv" --release

SIM_STOP_PAID_AFTER_DAY=1 SIM_LIVE_TUNING='{"openingUpgradeScalePermille":990}' \
  "$sim" launch-v1 "$trial/opening-min" 84 8 all Best
python3 tools/economy-sim/launch-v1-summary.py "$trial/opening-min/seeds.csv" --variant
SIM_LIVE_TUNING='{"openingUpgradeScalePermille":990}' "$sim" opening "$trial/opening-min.csv" 8
"$sim" opening "$trial/opening-default.csv" 8

event='{"event":{"id":"return_weekend","startAt":4666600000,"endAt":4839400000}}'
SIM_STOP_PAID_AFTER_DAY=1 SIM_LIVE_TUNING="$event" \
  "$sim" launch-v1 "$trial/return-weekend" 84 8 all Best
SIM_LIVE_TUNING="$event" "$sim" launch-v1 "$trial/return-weekend-effect" 63 2 all Best

"$sim" live-ops "$trial/live-ops" 8
SIM_RULES='secondEventSlotResets=18' "$sim" live-ops "$trial/slot18-seed5" 8 45 5
"$sim" live-ops "$trial/slot19-seed5" 8 45 5
```

대조에서 `SIM_STOP_PAID_AFTER_DAY=1`은 무과금 84일을 유지하고 다른 프로필은 마지막 앱 구매일을 관측한 뒤 종료한다. 해당 프로필에 적용되는 출시 지표는 마지막 앱 구매일과 순서다. 주차 반동은 별도로 63일 전체를 실행했다.

이전 후보는 격리 워크트리 `fa1caca`에서 넓은 티어 1~2 설정을 그대로 시험한다. 티어 1·강화 단계 1~9 대조는 [starter-probe.patch](launch-v17-data/starter-probe.patch), 앱당 한 단계 및 첫 초기화 해시 대조는 [prefix-probe.patch](launch-v17-data/prefix-probe.patch)를 각각 적용한다. 해시 대조는 `opening-prefix` 명령이며, 예를 들어 `SIM_RULES='openingProbeApp=memo,openingProbeRank=1'`과 990‰를 사용한다. 확정 코어에서 같은 990‰ 첫 60분 CSV를 다시 실행해 격리 값과 일치함을 확인했다. [코어 원본 LiveTuning.kt](../../core/src/main/kotlin/com/graviton94/notificationcleaner/core/LiveTuning.kt) · [시뮬레이터 진입점 EconomySim.kt](../../tools/economy-sim/src/main/kotlin/EconomySim.kt)
