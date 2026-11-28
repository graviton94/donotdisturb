-- GoogleSQL. Replace PROJECT_ID.analytics_123456789 with the Firebase export project and dataset.
-- Scope: 14 complete UTC days, stable export, ordinary production Android.
-- Result columns are specified in the final SELECT. 설치당 보고일의 최고 앱 강화 단계. 300명 이상 베테랑에서 p50 25 미만이면 경보.
DECLARE data_through DATE DEFAULT DATE_SUB(CURRENT_DATE('UTC'), INTERVAL 4 DAY);
DECLARE scan_start DATE DEFAULT DATE_SUB(data_through, INTERVAL 13 DAY);
WITH events AS (
  SELECT user_pseudo_id AS player, event_timestamp AS ts, event_params
  FROM `PROJECT_ID.analytics_123456789.events_*`
  WHERE _TABLE_SUFFIX BETWEEN FORMAT_DATE('%Y%m%d', DATE_SUB(scan_start, INTERVAL 1 DAY))
                          AND FORMAT_DATE('%Y%m%d', DATE_ADD(data_through, INTERVAL 1 DAY))
    AND app_info.id = 'io.github.graviton94.donotdisturb' AND platform = 'ANDROID'
    AND user_pseudo_id IS NOT NULL AND event_name = 'growth_snapshot'
    AND DATE(TIMESTAMP_MICROS(event_timestamp), 'UTC') BETWEEN scan_start AND data_through
    AND NOT EXISTS (
      SELECT 1 FROM UNNEST(event_params) p
      WHERE (p.key = 'debug_mode' AND p.value.int_value = 1)
         OR (p.key = 'traffic_type' AND p.value.string_value = 'internal'))
),
decoded AS (
  SELECT player, ts,
    (SELECT ANY_VALUE(p.value.string_value) FROM UNNEST(event_params) p WHERE p.key = 'id') AS axis,
    (SELECT ANY_VALUE(p.value.string_value) FROM UNNEST(event_params) p WHERE p.key = 'metric_id') AS metric_id,
    (SELECT ANY_VALUE(p.value.string_value) FROM UNNEST(event_params) p WHERE p.key = 'profile') AS profile,
    (SELECT ANY_VALUE(p.value.int_value) FROM UNNEST(event_params) p WHERE p.key = 'max_app_rank') AS n,
    (SELECT ANY_VALUE(p.value.int_value) FROM UNNEST(event_params) p WHERE p.key = 'quoted_milliminutes') AS quote,
    (SELECT ANY_VALUE(p.value.int_value) FROM UNNEST(event_params) p WHERE p.key = 'age_days') AS age_days
  FROM events
),
metrics AS (
  SELECT * FROM decoded WHERE NULLIF(metric_id, '') IS NOT NULL
  QUALIFY ROW_NUMBER() OVER (PARTITION BY player, metric_id ORDER BY ts DESC) = 1
)
SELECT profile, COUNT(*) AS installs, APPROX_QUANTILES(rank, 100)[OFFSET(50)] AS p50_stage,
    APPROX_QUANTILES(rank, 100)[OFFSET(90)] AS p90_stage, COUNT(*) >= 300
    AND APPROX_QUANTILES(rank, 100)[OFFSET(50)] < 25 AS alert
  FROM (SELECT player, profile, MAX(n) AS rank FROM metrics WHERE n > 0 AND age_days >= 84 GROUP BY player, profile)
  GROUP BY profile ORDER BY profile;
