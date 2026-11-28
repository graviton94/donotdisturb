# v1.8 원자료

- `release-verdict.md`와 `release-csv-sha256.tsv`는 화면 기준 40개 시나리오의 84일 판정과 원본 바이트 대조다. 셋이 동일한 원본 CSV는 v1.7 `operating/`에서 다시 쓴다. `final-code-seed1-check.tsv`는 최종 코어로 프로필당 시드 1을 한 번 더 재생한 대조다.
- `long-light/`는 무과금 시드 1, 하루 1×15분, 1,095일이다. `*.csv.gz`는 원자료이며 `gzip -dc`로 읽는다. `checkpoints.csv`는 시점 지표, `cadence.csv`는 최근 28일 유효 환생 사이 활성 시간, `goal-times.csv`는 실제 관측한 구매·기록·미션·등급 사이 간격이다. `light-checkpoints/`는 각 종료 시점의 29일 원본 구간이다.
- `full-year-observations.csv`는 4×15분 보완 실행의 365일 체크포인트에 출력한 무과금 및 울트라 시드 1 수치다.
- `record-only/`는 장기 활동 보장과 시작 자금 전환 전 개발 대조판의 1년·3년 요약이다.
- `event-controls/`, `event-windows/`는 하루 4×15분, 5프로필 시드 1, 168일이다. 창은 `event-schedule.json`에 있다. `event-pairs.csv`와 `event-order.csv`는 같은 시드 대조 결과다. 실제 주간 시작 시각은 캠페인 UTC 날짜에 맞춰 별도로 지정한다.
- `weekday-challenge.csv`는 UTC 30주, 고정 간격 추천·무작위 스와이프 원점수 및 정규화 점수다. `tail/`은 Lv10000 및 강화 5000에서 운영 코어가 반환한 실제 정수와 표시값이다.

명령과 기준은 [../LAUNCH-V18-REPORT.md](../LAUNCH-V18-REPORT.md)에 있다.
