# 비공개 테스트 BigQuery 쿼리 검증

## 1. 실행과 해석

[closed-test-queries.sql](closed-test-queries.sql) 상단의 프로젝트·`analytics_<숫자>` 데이터 세트, `cohort`, 스캔 날짜를 바꿔 BigQuery에서 실행한다. `events_YYYYMMDD` 일별 내보내기만 집계한다. `events_intraday_*`와 날짜가 겹쳐 중복되는 경우를 피한다. 실험 빌드에는 `-PDND_COHORT=closed-01`과 같은 값을 쓰고 SQL의 `cohort`도 맞춘다. 운영 대시보드는 결과의 기준 시각과 최종 내보내기 날짜를 함께 기록한다.

| 열 | 뜻 |
|---|---|
| `metric`, `profile` | 지표와 구간. 반복 동기화만 같은 세션의 프로필을 붙인다. 프로필이 빠진 경우 `unknown`으로 분리한다. |
| `samples`, `installs`, `eligible_installs` | 사용한 관측 수, 관측이 있는 Firebase 가명 설치 수, 해당 창 또는 코호트에서 관찰할 수 있는 설치 수. 반복에서는 설치 모수가 확인되지 않아 마지막 열이 비어 있다. |
| `value`, `p90` | `value`는 행의 대표값이다. 초반 대기는 P90, 동기화는 중앙값, 비율은 0~1이다. `p90`은 순위형 수치에 함께 표시한다. 동기화는 일, 나머지 시간은 초다. |
| `status` | 계측표 §3 기준의 `normal` / `warning` / `problem`. 표본이 작거나 완료 사례가 없으면 `insufficient`다. |

- 본편 첫 밀기부터 조작 가능 600초까지 본다. 접속별 시계의 시작값을 빼고 닫힌 접속을 이어 붙인다. 기기 종료로 마지막 값이 없으면 관측된 끝에서 자른다. 첫 밀기와 마지막 관측을 실제 진행 공백의 끝점에 넣고, 가장 긴 값 한 개만 설치별로 집계한다. 시간제 조각과 오프라인 지급의 레벨업은 진전에서 제외한다.
- 추천은 설치·세션·노출 ID로 짝짓는다. 성공 또는 의도한 시트를 연 첫 클릭만 인정한다. “60초 이내 성공 없음” 비율은 60초를 실제 관측했거나, 그 전에 이미 성공한 추천을 분모로 삼는다. 첫 고유 구매·강화·피버 P90은 도달한 설치에서 계산하므로 `installs/eligible_installs`를 함께 본다.
- 보상만 보인 비율은 동일 공백의 체크포인트 중 가장 긴 한 건을 사용해 `SUM(reward_only_ms) / SUM(gap_ms)`로 계산한다. 공백이 첫 밀기 전에 시작됐으면 제외한다. 화면의 0.5초 시계 체크포인트를 위해 첫 10분 종료 체크포인트에 한해 최대 1초 오차를 허용한다.
- 첫 동기화는 Firebase `first_open`부터 `sync_no=1`까지다. 반복은 코어 `interval_ms`가 있는 완료 건을 쓰고 동일 설치·동기화 번호의 재전송을 접는다. 14일만 본 신규 설치에서는 첫 동기화 사례의 부족을 예상하며, 진행 저장으로 참여한 테스터의 반복 관측은 별도 코호트로 실행한다.

## 2. 가짜 표본 대조

실제 개인정보가 없는 [events.csv](closed-test-query-data/events.csv) 355행과 24개 가짜 설치를 사용했다. 플레이 표본 12개에는 다른 빌드·디버그·내부·도전 이벤트, 두 접속의 시계 재시작, 같은 숫자 추천 ID 재사용, 짧아서 결과를 모르는 추천, 중복 공백 체크포인트를 넣었다. 동기화 표본 12개에는 첫·반복 동기화와 중복 지급 이벤트를 넣었다.

| 지표 | 표본에서 확인한 값 |
|---|---:|
| 설치별 최장 진행 공백 P90 / 120초 초과 비율 | 160초 / 2÷12 |
| 추천 첫 유효 클릭 P90 / 60초 성공 없음 | 30초 / 2÷12 |
| 보상만 보인 시간 비율 | 105÷420 = 25%, 2설치로 판정 유보 |
| 첫 구매 / 강화 / 피버 P90 | 60 / 80 / 330초 |
| 첫 동기화 중앙 / 광고 반복 중앙·P90 | 28일 / 7일·9.25일 |

가짜 CSV를 Firebase의 반복 파라미터 STRUCT로 재구성하고, 같은 SQL의 BigQuery 문법을 DuckDB로 변환해 **전체 10행을 [expected.csv](closed-test-query-data/expected.csv)와 대조했다**. 검증은 로컬 가짜 자료로 했다.

```bash
python3 -m pip install --target /tmp/dnd-sql-deps duckdb==2.0.1 sqlglot==30.37.0
PYTHONPATH=/tmp/dnd-sql-deps python3 tools/kpi/verify_closed_test.py
```

기준 원본은 `ccr-balance-port`의 `215e043`, `docs/balance/closed-test-metrics.md` §3과, 화면 브랜치 `ccr-9efafd3c-bh5fdz`의 `6be9650`, `docs/status/screen.md`의 12/4 계측 계약이다. [Firebase BigQuery 내보내기 스키마](https://support.google.com/analytics/answer/7029846)
