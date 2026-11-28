# Firebase Analytics 내보내기 조회

각 파일은 독립 GoogleSQL 스크립트다. `PROJECT_ID.analytics_123456789`를 실제 Firebase 내보내기 프로젝트와 데이터 세트로 바꾸고 BigQuery 콘솔에서 실행한다. `opening-gaps.sql`에는 출시 UTC 날짜를 DATE 쿼리 매개변수 `launch_day`로 전달한다.

```bash
bq query --use_legacy_sql=false --parameter='launch_day:DATE:YYYY-MM-DD' < opening-gaps.sql
```

일별 `events_YYYYMMDD`만 읽는다. 이벤트 타임스탬프로 UTC 날짜를 만든다. 속성 시간대와 다를 수 있어 테이블 검색은 앞뒤 하루를 더 포함한다. 보통 UTC D−4까지 집계하며 첫 주 경보는 UTC 어제까지 잠정 집계한다. GA4의 갱신 기간이 지나면 값을 다시 비교한다. 계정 UID·영수증·광고 지급 번호는 조회 기준에 쓰지 않는다. 디버그 및 내부 트래픽 플래그를 걸고 QA는 별도 Firebase 스트림이나 프로젝트를 쓰면 출시 분모에 섞이지 않는다.

| 파일 | 지표 | 경보 |
|---|---|---|
| [retention.sql](retention.sql) | D1·D7·D30, 최근 완결 14 코호트 | 300명 이상에서 25%·10%·4% 미만 |
| [ftue-funnel.sql](ftue-funnel.sql) | 설치 24시간 안에 가이드 단계별 도달과 완료·건너뛰기 | 300명 이상에서 구매 가능 도달 75% 또는 완료 60% 미만 |
| [first-purchase.sql](first-purchase.sql) | 설치 후 7일 첫 거래·지급 성공 전환 | 300명 이상에서 0.8% 미만 |
| [rewarded-ads.sql](rewarded-ads.sql) | 비패스 사용자의 참여율, 노출 후 지급률 | 대상 300명 이상에서 참여 15% 미만, 노출 100개 이상에서 지급률 85% 미만 |
| [sessions.sql](sessions.sql) | UTC 일별 세션 수와 화면·활성 시간 | 설치 300명 이상에서 p50 하루 1회 이하, 요약 300건 이상에서 화면 시간 p50 180초 미만 |
| [opening-gaps.sql](opening-gaps.sql) | 출시 첫 주 설치자의 첫 60분 진전 간격 | 각 구간 관측 300명 이상에서 0~10분 p90 >60초, 10~30분 p90 >180초 |
| [physical-chains.sql](physical-chains.sql) | 무과금 일반 수동 스와이프 중 물리 폭발 3회 이상 | 설치 300명 및 스와이프 표집 1,000건 이상에서 초반 25%·후반 45% 미만 |
| [progression-risk.sql](progression-risk.sql) | 무과금 첫 6티어 실제 구매와 Lv76 이전 해금 공백 | 설치 300명 이상에서 첫 6티어 중앙 >28.1일 또는 34.50일 초과·미구매 >10%. 해금 계측 설치 300명 이상에서 공백 중앙 >7.1일 또는 p90 >9.1일 |

첫 60분 쿼리는 첫 7일의 세션 종료·체크포인트 요약을 연결해 누적 **게임 화면 전경 시간**으로 계산한다. 해당 구간 끝까지 관측한 설치가 분모이며, 전체 코호트 수와 관측 수를 함께 반환한다. 레벨업과 첫 앱 구매가 같은 시각이면 한 점으로 세고 구간 양 끝의 무진전 시간도 포함한다. 초반 이탈은 가이드 퍼널과 구간 관측률에서 함께 본다. 결제·광고는 성공을 검증하고 지급 저장까지 끝난 때를 센다.

## 첫 주 경보 대응

| 조건 | 조치 |
|---|---|
| 관측 300명 미만 또는 요약 누락 증가 | 1000‰를 유지하고 시작·요약·진전 이벤트 연결률과 가이드 종료/이탈을 확인 |
| 0~10분 p90 >60초 | 첫 구매·힌트·가이드 단계 이탈을 먼저 분리한다. 메모의 첫 강화비가 병목이면 990‰를 신규 설치 10%에 시험한다. 그 외에는 기본값을 유지한다. |
| 10~30분 p90 >180초 | 1000‰를 유지한다. 990‰ 대조의 p90도 같았으므로 구간별 해금·첫 앱 구매·목표 칩 노출을 점검한다. |
| 실험군에서 0~10분 p90 개선이 없거나 10~30분·가이드·첫 6티어 경보가 악화 | 원격값을 1000‰로 복귀. 첫 회차 가격을 이미 확정한 계정은 다음 회차까지 기존 가격을 쓴다. |
| 두 구간이 목표 안이고 관측률도 유지 | 1000‰ 유지. 첫 60분은 출시 기본 경제 판정과 별도로 관리한다. |

[분모와 이벤트 계약](../live-kpi.md) · [운영 설정](../remote-tuning.md) · [8주 운영표](../live-calendar.md)

SQL 8개는 SQLGlot의 BigQuery 문법으로 파싱하고 합성 GA4 이벤트로 결과를 검증했다. 현장 프로젝트의 실행 결과는 계측 연결 뒤 확인한다. 재현은 저장소 루트에서 `python3 tools/economy-sim/check-kpi-sql.py`(SQLGlot 30.35.0, DuckDB 2.0.1)다. [합성 데이터 검증 원본](../../../tools/economy-sim/check-kpi-sql.py)

## 매일 경보 요약

Firebase 내보내기 조회 권한이 있는 운영 계정으로 Google Cloud CLI를 인증한 뒤 실행한다. 기본값은 쿼리당 20GB 상한, US 위치다. 데이터 세트 위치가 다르면 `--location`을 맞춘다. 조회 ID에는 환경의 실제 프로젝트 ID와 내보내기 데이터 세트를 붙인다.

```bash
python3 tools/kpi/daily_report.py my-project.analytics_123456789 \
  --launch-day 2026-12-01 --location US --output daily-alerts.md
```

첫 주는 운영 담당자가 수동 확인한다. 예약 실행을 연결할 때는 작업 프로젝트의 BigQuery Job User와 해당 분석 데이터 세트의 BigQuery Data Viewer 권한만 읽기 전용 계정에 부여한다. 별도 결과 테이블과 서비스 키는 필요 없다. 표준 출력 또는 지정 마크다운에는 임계값에 걸린 행만 쓰고, 실패한 쿼리 이름과 실패 횟수를 구분한다. 실패가 있으면 종료 코드 2이므로 경보 0건과 구분한다.

| 신규 SQL 원본 | 지표 |
|---|---|
| [achievement-ranks.sql](achievement-ranks.sql) | 업적 축별 최고 수령 등급 p50/p90 |
| [app-upgrade-stages.sql](app-upgrade-stages.sql) | 프로필별 최고 앱 강화 단계 p50/p90 |
| [prestige-intervals.sql](prestige-intervals.sql) | 유효 환생 사이 활성 플레이 p50/p90 |
| [income-reward-minutes.sql](income-reward-minutes.sql) | 수입 기준 보상 표시 분과 실제 지급 분 p50/p90 |
