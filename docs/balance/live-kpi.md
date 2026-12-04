# 방해 금지! 라이브 경제와 플레이 KPI

분석은 Play 프로덕션 빌드의 이벤트 수집 동의 설치를 기준으로 한다. QA와 디버그, 재전송 중복, 알림 동의만 하고 끝난 실행은 별도로 집계한다. 설치 단위는 Firebase의 가명 설치 식별자다. Firebase Auth 계정과 결합하는 경우에는 정책상 허용된 내부 가명 키를 사용한다. 분석 이벤트에 이메일, UID 원문, 영수증 또는 광고 지급 ID를 넣지 않는다.

시뮬레이션은 참여가 정해진 플레이어가 84일 동안 수행할 수 있는 게임을 재생한다. 유저의 재접속·구매·광고 선택 확률에는 예측값이 없다. 아래 경보값은 초기 검토 기준이며, 추적 모집단이 최근 14개 완결 설치 코호트에서 300명 이상일 때 적용한다. 두 완결 코호트 연속 경계 이탈이면 원인 분석을 시작한다. 구매와 광고 오류는 분모 100 미만일 때 값과 표본 수만 보여 준다.

| KPI | 분자 / 분모 또는 구간 | 화면 기준 시뮬에서 확인할 값 | 초기 경보 |
|---|---|---|---|
| D1·D7·D30 잔존 | 설치일 UTC 코호트의 정확히 N일째 `game_session_start` 발생 설치 / 해당 날짜까지 관측이 끝난 설치. 가이드 진행을 포함한다. | 자발 잔존 추정 불가 | 각각 25%·10%·4% 미만 |
| 첫 가이드 | 첫 24시간 첫 도달 단계별 설치 / 게임 첫 시작 설치. 1 안내, 2 첫 폭발, 3 다음 스와이프, 4 첫 앱 구매 가능, 5 상점, 6 첫 앱 구매, 9 종료. 완료와 건너뛰기를 각각 본다. | 4.5초 기준 첫 앱 구매 가능, 이후 60분 신규 진전 간격. 종료율 추정 불가. | 4단계 도달 75% 미만 또는 순수 완료 60% 미만 |
| 첫 유료 구매 전환 | 설치 후 7일 안에 첫 검증 유료 지급이 완료된 설치 / D7 성숙 설치. 갱신·복원 제외. 프로필과 SKU는 따로 본다. | 구매를 지정한 프로필만 있음. 전환 추정 불가. | 0.8% 미만 |
| 보상형 참여 | 광고가 가능한 활성 설치 중 적어도 한 번 `ad_impression`이 있는 설치 / 일일 비패스 활성 설치 | 광고형에 최대 5회/일, 무광고형 0회. 채택률 추정 불가. | 참여율 15% 미만 또는 실 노출→코어 지급 성공 85% 미만 |
| 세션 길이·빈도 | 게임 화면 사용 시간 p50/p90, 설치×활성일당 세션 수 p50/p90. 30분 이상 전경 이탈하면 새 세션. | 15분 × 4 세션과 첫 60분 연속 시험. 현장 평균을 예측하지 않는다. | p50 화면 사용 3분 미만 또는 일일 세션 수 p50 1회 이하 |
| 진행 및 BM | 설치→첫 초기화·첫 5/6티어 구매·첫 동기화·마지막 앱까지 실제 경과일, 활성시간을 함께 분석. 두 시간축과 시드 시험을 비교한다. | v1.5 무과금 1.34·6.00·28.00422·34.43·71.25일 중앙. 광고 마지막 앱 54.00일(×1.319). | 동일 행동량(일 45~75분) 코호트에서 출시 목표 구간을 벗어나거나 광고 가속 1.25배 미만 |
| 손맛·과열·오프라인 | 물리 3폭발 이상 / 유효 수동 입력. 오프라인 P / (활성+오프라인 P). 잘린 P / 과열 상한 전 P. 개인 비율을 집계한다. | v1.5 초반 26.62%·후반 45.59%, 무과금 오프라인 46.00%, 과열 중앙/최악 0.04%/4.54%. | 후반 45% 미만, 오프라인 30~50% 이탈, 과열 중앙 5% 초과. QA 장기 세이브는 별도. |

## 기존 이벤트 해석

- `ftue_step{step}`은 로컬 진행 저장 시 발행된다. 9는 완료와 건너뛰기가 합쳐져 있고, 복귀 로드로 초기 단계가 다시 발행될 수 있다. 설치×단계의 첫 발생만 쓴다.
- 온보딩 v3는 `flow=onboarding_v3`와 `step_id`로 페이지를 구분한다. 기존 번호는 인사(1), 첫 폭발 뒤 칭찬(2), 자유 플레이 전환(9)에만 붙인다. 전환은 `ftue_exit{outcome:completed,step:9}`, 첫 후속 안내의 끝은 `ftue_step{step_id:done}`이다. 기존 3~6단계 알림은 v3에서 의미가 달라 해당 버전 코호트에 적용하지 않는다.
- `purchase{product}`는 Play 응답 성공을 받았을 때 웹에서 발생한다. 복원·갱신·일회 지급과 정확히 구별하려면 네이티브 거래 처리 결과를 사용한다.
- `ad_show{slot}`은 SDK 호출 시도다. `ad_reward{slot,code}`는 SDK 보상 응답이며 코어 지급 여부와 구분한다. `ad_fail`의 `code`로 로딩·동의·실패를 구분한다.
- `login{method}`는 시도다. 성공 및 본게임 진입과 구분한다. Firebase 자동 `first_open`, `session_start`, `user_engagement`로 설치·전경 사용을 대조할 수 있지만 타이틀과 실제 판 이용 시간은 구분되지 않는다.

## 화면·플랫폼에 요청할 계측

| 이벤트 | 파라미터 | 발행 시점 |
|---|---|---|
| `game_session_start`, `session_summary` | `session_id,trigger` / `session_id,foreground_ms,active_ms,swipes,profile` | 본게임 시작·30분 경과 재진입 및 종료. 단말 장기 중단은 마지막 체크포인트로 종료 처리. |
| `ftue_exit` | `outcome,step,elapsed_ms` | 완료·건너뛰기 분리. |
| `purchase_granted` | `product,outcome,first,renewal` | 검증·코어 저장 후 첫 반영, 복원과 구분. `first`는 실제 구매 첫 1회. |
| `ad_impression`, `ad_grant` | `slot,attempt_id` / `slot,attempt_id,outcome` | AdMob 노출 콜백과 코어 저장 성공. `attempt_id`는 새 로컬 추적용 값이며 SDK 지급 ID와 다르다. |
| `login_result` | `method,outcome` | 네이티브 로그인 결과. |
| `level_up`, `app_first_buy` | `level,highest,mode` / `app,tier,mode` | 게임의 레벨 갱신과 앱 최초 보유. 다단계 레벨업은 최종값 1회. |
| `reset`, `sync` | `level,reward_log10,lifetime_log10,active_ms` | 유효 지급 저장 뒤. |
| `chain` | `physical,waves,k,end,actor,mode,sample_rate` | 권장 1/20 고정 표집. 개인 평균은 세션 합산도 함께 사용. |
| `offline_paid`, `economy_summary` | `away_ms,eligible_ms,paid_log10,bonus_bp` / `active_log10,offline_log10,clipped_log10,physical3,manual_swipes,tuning_revision,event_id` | 복귀 지급과 세션 종료. 큰 수의 로그는 영수증이 아닌 정산 집계로 만든다. |
| `book_claim`, `weekly_grant` | `at,pieces,data,vouchers` / `tier,pieces` | 저장에 실제 반영된 지급 1회. |

광고형 코호트의 광고 가속은 일괄 평균에서 인과 효과로 해석하지 않는다. 무광고·광고형의 활성 시간과 최고 도달 수준을 맞춰 경보를 본다. 롤아웃 시점은 앱 버전·콘텐츠 팩·튜닝 리비전으로 분리한다.

[화면 이벤트 원본](../../tools/game-page/game.tpl.html) · [Firebase Analytics 브리지](../../app/src/main/java/com/graviton94/notificationcleaner/platform/Telemetry.kt) · [출시 기준선](LAUNCH-V15-REPORT.md)

## v1.7 BigQuery

[실행 SQL과 첫 주 대응표](kpi-sql/README.md)를 사용한다. 위치와 출력 열·경보 표본은 각 파일 머리에 있다. 초기 진행 경보는 첫 10분 p90 60초, 10~30분 p90 180초를 쓴다. 이는 출시 기준 16개와 별도의 라이브 지표다.

화면의 기존 `level_up`, `chain`, `buy_*`, `reset`, `sync`, `offline_return`, `challenge_end`는 병합된 버전에서 확인했다. 다음 값은 조회에 필요한 계약이다.

| 이벤트 | SQL에 필요한 값 |
|---|---|
| `level_up`, `app_first_buy` | 기존 `level,highest,mode` / `app,tier,mode`에 `session_id`와 단조 증가 `foreground_elapsed_ms`를 추가한다. `mode`는 `normal` 또는 `challenge`. 같은 정산에서 여러 레벨이 오르면 시각은 공유하고 `highest`는 최종 최고치다. 스와이프 외 복귀·보상 정산에서 레벨이 올랐을 때도 발행한다. |
| `game_session_start`, `session_summary` | 같은 임의 `session_id`를 사용한다. `foreground_ms`는 배경 시간을 뺀 누적 화면 시간이며 `active_ms`는 그 안에서의 실제 입력/플레이 시간이다. 요약 갱신은 누적값이다. `profile`은 `free`, `ads`, `pass`, `spend30`, `spend100`이다. |
| `chain` | `physical`, `waves`, `k`, `end`, `actor`, `mode`, `sample_rate`에 당시 `profile`을 추가한다. 일반 수동 스와이프의 성공 응답 전부를 결과와 독립적으로 1/20 표집한다. 물리 폭발이 0인 입력도 표본 후보에 포함한다. `actor`는 `player` 또는 `auto`, `sample_rate`는 0.05 같은 실제 표집 확률이다. 화면의 `chainEnd` 비트만 보내면 분모를 구성할 수 없다. |
| `ftue_exit` | `outcome`은 `completed` 또는 `skipped`. 가이드 단계 9는 화면 종료 공통 상태다. |
| `purchase_granted` | 지급 저장 성공 `outcome=granted`, 첫 실제 구매 `first=1`, 갱신 아님 `renewal=0`. 복원은 `outcome=restored`로 분리한다. |
| `ad_impression`, `ad_grant` | 노출 콜백부터 저장 확인까지 동일한 로컬용 `attempt_id`. 지급 성공 `outcome=granted`. |
| `content_unlock` | 진행 위험 분석용 추가 이벤트다. 영구 진전마다 `id,kind,mode`를 보낸다. 같은 ID는 설치 안에서 한 번으로 집계한다. 앱·카드·덱 슬롯·판/백업 상점의 실제 해금을 포함한다. |
| `cosmetic_exchange` | 교환 저장 후 `id,kind,cost,pieces_after,first`를 발행한다. 첫 교환 여부는 저장 전 보유권으로 판정한다. |
| `economy_summary` | 비교군 식별을 위해 `opening_upgrade_scale_permille`을 추가한다. **세이브에 잠긴 가격**을 보고하며 현재 RC 응답의 후보값과 구분한다. |

기존 요청의 나머지 이벤트와 파라미터도 적용한다. 출시 첫 주에는 쿼리 경보와 필드 누락률을 함께 확인하고 실제 분석 데이터에 연결되기 전에는 라이브 값을 미관측으로 표시한다.

## v1.8 장기 성장 계측

기존 이벤트는 유지한다. 장기 목표 수령과 장기 성장 창에서만 아래를 추가한다. 각 `metric_id`는 설치에서 중복되지 않는 세션 ID와 행동 순번의 조합을 쓴다. 구매 토큰, Firebase UID, 개인 식별자 및 큰 수 원문을 이 파라미터로 전송하지 않는다. 표본 미달은 품질 미확인으로 표시하고 실제 0과 구분한다.

| 이벤트 | 파라미터 | 경보 |
|---|---|---|
| `growth_snapshot` | `metric_id, profile, age_days, max_app_rank` · 일반 세션 마지막에 1건. 세션 중 관측한 최고 강화 단계를 쓰고 초기화 직전 값을 포함 | 84일 지난 계정 300개 이상에서 단계 p50 <25 |
| `achievement_rank` | `metric_id, id, rank, age_days` · 코어 지급 성공 및 하루 마지막 세션 때 전체 축의 0·1 포함 등급 | 해당 등급 활동 계정 300개 이상에서 p50 <2 |
| `prestige_paid` | `metric_id, id=reset\|sync, interval_active_ms` · 같은 종류의 유효 지급 사이 일반 플레이 활성 시간. 첫 지급은 간격 표본에서 제외 | 초기화 p50 >45 또는 p90 >90분, 동기화 p50 >60 또는 p90 >120분 · 각 300개 계정 |
| `income_reward` | `metric_id, id, quoted_milliminutes, actual_milliminutes` · 같은 코어 정산에서 `rewardMinutes`와 `actualRewardMinutes`를 1,000배 반올림 | 보상원별 300개 계정 이상이고 실제/표시 중앙값 <50% |

계정 가입일 자료는 코어의 설치 UTC 일과 일치시킨다. 경보가 나면 과열 상한, 수입 표본 0, 활성 시간 단절, 이전 지급 마커 유무를 먼저 분리한다. 원격 조정에는 기존 `remote-tuning.md` 범위를 쓴다. 자동화 명령과 운영 권한은 [kpi-sql/README.md](kpi-sql/README.md)에 있다.

## v1.9 자동 실행 및 계측

- `economy_summary`는 세션의 직접·자동·활성 P, 실제 오프라인 P, 과열로 잘린 P를 따로 집계한다. 필드는 `active_p_log10`, `offline_p_log10`, `capped_p_log10`이며 방치 시간 상한으로 지나간 분은 과열 손실에 합산하지 않는다. 각 집계는 화면이 받은 정수 P를 먼저 합한 뒤 로그로 변환한다. 지급이 없으면 −1이다. 조각·데이터 및 도전판 P는 집계에서 제외한다.
- `reset`·`sync`의 `lifetime_log10`은 갱신 직후 전체 백업파일 또는 전체 GB 값이다. `prestige_paid`는 실제 지급이 있고 활성 간격이 양수인 정산의 `interval_active_ms`를 담는다. `growth_snapshot`, `achievement_rank`, `income_reward`, `content_unlock`은 장기·해금 경보 쿼리의 모수다.
- `chain`은 일반판 수동 스와이프를 성공 여부와 분리해 물리 폭발이 0개인 성공 입력도 약 5% 표본에 포함한다. 업적·순위·결제 이벤트에는 계정 이메일 또는 실제 이름을 실지 않는다.
- **BigQuery balance alerts**는 `main`에서 매일 UTC 07:35와 수동으로 실행한다. 검증 브랜치 푸시에서도 생산 데이터 읽기 전용 점검을 실행한다. 데이터 세트가 하나면 자동 탐색한다. 여러 개면 저장소 변수 `BQ_DATASET`에 이 앱의 `analytics_<숫자>`를 지정한다. 공개 출시 UTC 날짜를 `BQ_LAUNCH_DAY`로 지정하면 첫 60분 경보도 실행한다. 지정 전에는 나머지 11개를 먼저 실행한다. 쿼리당 2GB 한도, 경보 Markdown 30일 보관으로 설정했다.

**사용자가 할 IAM 설정**

Google Cloud Console에서 앱의 Firebase 프로젝트를 열고 **IAM 및 관리자 → IAM → 기존 Firebase 배포 서비스 계정 → 역할 추가**에서 **BigQuery 작업 사용자**(`roles/bigquery.jobUser`)를 프로젝트에 추가한다. **BigQuery → analytics_<숫자> → 공유 → 권한 관리**에서 동일 계정에 **BigQuery 데이터 뷰어**(`roles/bigquery.dataViewer`)를 주면 판독 범위를 해당 데이터 세트로 좁힐 수 있다. 이 계정은 이미 GitHub의 `FIREBASE_SERVICE_ACCOUNT`에 등록되어 있다. 새 키나 시크릿을 만들 필요가 없다. 권한 적용 후 데이터를 읽어 실제 경보 집계를 확인한다.

[자동화 원본](../../.github/workflows/kpi-nightly.yml) · [12개 SQL](kpi-sql/README.md) · [러너](../../tools/kpi/daily_report.py)
