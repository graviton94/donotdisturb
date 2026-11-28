-- GoogleSQL. Replace PROJECT_ID.analytics_123456789 with the Firebase export project and dataset.
-- D1/D7/D30 exact UTC day, pooled last 14 mature install dates per offset.
-- Columns: day_n, first_cohort, last_cohort, installs, returned, retention, threshold, alert.
-- Alert at >=300 installs and D1 <25%, D7 <10%, or D30 <4%.
DECLARE data_through DATE DEFAULT DATE_SUB(CURRENT_DATE('UTC'), INTERVAL 4 DAY);
DECLARE scan_start DATE DEFAULT DATE_SUB(data_through, INTERVAL 46 DAY);
WITH event_rows AS (
  SELECT user_pseudo_id AS player, event_name, event_timestamp AS ts,
         DATE(TIMESTAMP_MICROS(event_timestamp), 'UTC') AS utc_day, event_params
  FROM `PROJECT_ID.analytics_123456789.events_*`
  WHERE _TABLE_SUFFIX BETWEEN FORMAT_DATE('%Y%m%d', DATE_SUB(scan_start, INTERVAL 1 DAY))
                        AND FORMAT_DATE('%Y%m%d', DATE_ADD(data_through, INTERVAL 1 DAY))
    AND app_info.id = 'io.github.graviton94.donotdisturb' AND platform = 'ANDROID'
    AND user_pseudo_id IS NOT NULL
    AND event_name IN ('first_open', 'game_session_start')
    AND DATE(TIMESTAMP_MICROS(event_timestamp), 'UTC') BETWEEN scan_start AND data_through
    AND NOT EXISTS (
      SELECT 1 FROM UNNEST(event_params) AS p
      WHERE (p.key = 'debug_mode' AND p.value.int_value = 1)
         OR (p.key = 'traffic_type' AND p.value.string_value = 'internal')
    )
),
installs AS (
  SELECT player, MIN(utc_day) AS cohort
  FROM event_rows WHERE event_name = 'first_open' GROUP BY player
),
returns AS (
  SELECT DISTINCT player, utc_day FROM event_rows WHERE event_name = 'game_session_start'
),
rules AS (
  SELECT * FROM UNNEST([STRUCT(1 AS day_n, 0.25 AS threshold), (7, 0.10), (30, 0.04)])
),
result_counts AS (
  SELECT r.day_n, r.threshold, MIN(i.cohort) AS first_cohort, MAX(i.cohort) AS last_cohort,
         COUNT(i.player) AS installs, COUNT(a.player) AS returned
  FROM rules r
  LEFT JOIN installs i ON i.cohort BETWEEN DATE_SUB(DATE_SUB(data_through, INTERVAL r.day_n DAY), INTERVAL 13 DAY)
                                       AND DATE_SUB(data_through, INTERVAL r.day_n DAY)
  LEFT JOIN returns a ON a.player = i.player AND a.utc_day = DATE_ADD(i.cohort, INTERVAL r.day_n DAY)
  GROUP BY r.day_n, r.threshold
)
SELECT day_n, first_cohort, last_cohort, installs, returned,
       SAFE_DIVIDE(returned, installs) AS retention, threshold,
       installs >= 300 AND SAFE_DIVIDE(returned, installs) < threshold AS alert
FROM result_counts ORDER BY day_n;
