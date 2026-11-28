-- GoogleSQL. Replace PROJECT_ID.analytics_123456789 with the Firebase export project and dataset.
-- Scope: 14 complete UTC days, stable export, ordinary production Android.
-- Result columns are specified in the final SELECT. 경보는 사용자 300명 이상이고 실제 p50이 표시 목표 분의 반 미만일 때. 상한 정산도 포함.
DECLARE data_through DATE DEFAULT DATE_SUB(CURRENT_DATE('UTC'), INTERVAL 4 DAY);
DECLARE scan_start DATE DEFAULT DATE_SUB(data_through, INTERVAL 13 DAY);
WITH events AS (
  SELECT user_pseudo_id AS player, event_timestamp AS ts, event_params
  FROM `PROJECT_ID.analytics_123456789.events_*`
  WHERE _TABLE_SUFFIX BETWEEN FORMAT_DATE('%Y%m%d', DATE_SUB(scan_start, INTERVAL 1 DAY))
                          AND FORMAT_DATE('%Y%m%d', DATE_ADD(data_through, INTERVAL 1 DAY))
    AND app_info.id = 'io.github.graviton94.donotdisturb' AND platform = 'ANDROID'
    AND user_pseudo_id IS NOT NULL AND event_name = 'income_reward'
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
    (SELECT ANY_VALUE(p.value.int_value) FROM UNNEST(event_params) p WHERE p.key = 'actual_milliminutes') AS n,
    (SELECT ANY_VALUE(p.value.int_value) FROM UNNEST(event_params) p WHERE p.key = 'quoted_milliminutes') AS quote,
    (SELECT ANY_VALUE(p.value.int_value) FROM UNNEST(event_params) p WHERE p.key = 'age_days') AS age_days
  FROM events
),
metrics AS (
  SELECT * FROM decoded WHERE NULLIF(metric_id, '') IS NOT NULL
  QUALIFY ROW_NUMBER() OVER (PARTITION BY player, metric_id ORDER BY ts DESC) = 1
)
SELECT axis AS source, COUNT(DISTINCT player) AS installs, COUNT(*) AS samples,
    APPROX_QUANTILES(n / 1000.0, 100)[OFFSET(50)] AS p50_actual_minutes,
    APPROX_QUANTILES(n / 1000.0, 100)[OFFSET(90)] AS p90_actual_minutes,
    APPROX_QUANTILES(quote / 1000.0, 100)[OFFSET(50)] AS p50_quoted_minutes,
    COUNT(DISTINCT player) >= 300
      AND APPROX_QUANTILES(SAFE_DIVIDE(n, quote), 100)[OFFSET(50)] < 0.5 AS alert
  FROM metrics WHERE axis IS NOT NULL AND n >= 0 AND quote > 0 GROUP BY axis ORDER BY axis;
