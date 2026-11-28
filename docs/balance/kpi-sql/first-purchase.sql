-- GoogleSQL. Replace PROJECT_ID.analytics_123456789 with the Firebase export project and dataset.
-- First durable, verified, non-renewal in-app purchase within [install, install + 7 days).
-- Columns: first_cohort, last_cohort, eligible, purchasers, conversion, threshold, alert.
-- Alert at >=300 mature installs and conversion <0.8%. Restores, renewals and duplicate callbacks are excluded.
DECLARE data_through DATE DEFAULT DATE_SUB(CURRENT_DATE('UTC'), INTERVAL 4 DAY);
DECLARE scan_start DATE DEFAULT DATE_SUB(data_through, INTERVAL 23 DAY);
WITH event_rows AS (
  SELECT user_pseudo_id AS player, event_name, event_timestamp AS ts,
         DATE(TIMESTAMP_MICROS(event_timestamp), 'UTC') AS utc_day, event_params
  FROM `PROJECT_ID.analytics_123456789.events_*`
  WHERE _TABLE_SUFFIX BETWEEN FORMAT_DATE('%Y%m%d', DATE_SUB(scan_start, INTERVAL 1 DAY))
                        AND FORMAT_DATE('%Y%m%d', DATE_ADD(data_through, INTERVAL 1 DAY))
    AND app_info.id = 'io.github.graviton94.donotdisturb' AND platform = 'ANDROID'
    AND user_pseudo_id IS NOT NULL
    AND event_name IN ('first_open', 'purchase_granted')
    AND DATE(TIMESTAMP_MICROS(event_timestamp), 'UTC') BETWEEN scan_start AND data_through
    AND NOT EXISTS (
      SELECT 1 FROM UNNEST(event_params) AS p
      WHERE (p.key = 'debug_mode' AND p.value.int_value = 1)
         OR (p.key = 'traffic_type' AND p.value.string_value = 'internal')
    )
),
installs AS (
  SELECT player, MIN(ts) AS installed FROM event_rows WHERE event_name = 'first_open' GROUP BY player
),
cohorts AS (
  SELECT *, DATE(TIMESTAMP_MICROS(installed), 'UTC') AS cohort FROM installs
  WHERE DATE(TIMESTAMP_MICROS(installed), 'UTC') BETWEEN DATE_SUB(data_through, INTERVAL 20 DAY)
                                                    AND DATE_SUB(data_through, INTERVAL 7 DAY)
),
purchases AS (
  SELECT player, ts FROM event_rows
  WHERE event_name = 'purchase_granted'
    AND (SELECT ANY_VALUE(p.value.string_value) FROM UNNEST(event_params) p WHERE p.key = 'outcome') = 'granted'
    AND (SELECT ANY_VALUE(p.value.int_value) FROM UNNEST(event_params) p WHERE p.key = 'first') = 1
    AND (SELECT ANY_VALUE(p.value.int_value) FROM UNNEST(event_params) p WHERE p.key = 'renewal') = 0
),
result_counts AS (
  SELECT MIN(c.cohort) AS first_cohort, MAX(c.cohort) AS last_cohort, COUNT(DISTINCT c.player) AS eligible,
         COUNT(DISTINCT p.player) AS purchasers
  FROM cohorts c LEFT JOIN purchases p ON p.player = c.player AND p.ts >= c.installed AND p.ts < c.installed + 604800000000
)
SELECT *, SAFE_DIVIDE(purchasers, eligible) AS conversion, 0.008 AS threshold,
       eligible >= 300 AND SAFE_DIVIDE(purchasers, eligible) < 0.008 AS alert
FROM result_counts;
