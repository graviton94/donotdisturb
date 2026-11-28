-- GoogleSQL. Replace PROJECT_ID.analytics_123456789 with the Firebase export project and dataset.
-- Sample all successful manual ordinary sweeps independent of their outcome; include physical zero.
-- Columns: phase, installs, sampled_swipes, weighted_swipes, physical3_rate, threshold, alert.
-- Alert: >=300 free installs and >=1000 samples with 3+ physical bursts <25% days 1–14 or <45% day 15 onward.
-- Uses inverse sample probability weights. Rank wave numbers stay out of the physical count.
DECLARE data_through DATE DEFAULT DATE_SUB(CURRENT_DATE('UTC'), INTERVAL 4 DAY);
DECLARE scan_start DATE DEFAULT DATE_SUB(data_through, INTERVAL 45 DAY);
WITH event_rows AS (
  SELECT user_pseudo_id AS player, event_name, event_timestamp AS ts,
         DATE(TIMESTAMP_MICROS(event_timestamp), 'UTC') AS utc_day, event_params
  FROM `PROJECT_ID.analytics_123456789.events_*`
  WHERE _TABLE_SUFFIX BETWEEN FORMAT_DATE('%Y%m%d', DATE_SUB(scan_start, INTERVAL 1 DAY))
                        AND FORMAT_DATE('%Y%m%d', DATE_ADD(data_through, INTERVAL 1 DAY))
    AND app_info.id = 'io.github.graviton94.donotdisturb' AND platform = 'ANDROID'
    AND user_pseudo_id IS NOT NULL
    AND event_name IN ('first_open', 'chain')
    AND DATE(TIMESTAMP_MICROS(event_timestamp), 'UTC') BETWEEN scan_start AND data_through
    AND NOT EXISTS (
      SELECT 1 FROM UNNEST(event_params) AS p
      WHERE (p.key = 'debug_mode' AND p.value.int_value = 1)
         OR (p.key = 'traffic_type' AND p.value.string_value = 'internal')
    )
),
installs AS (
  SELECT player, MIN(utc_day) AS cohort FROM event_rows WHERE event_name = 'first_open' GROUP BY player
),
actions AS (
  SELECT e.player, DATE_DIFF(e.utc_day, i.cohort, DAY) AS age,
    (SELECT ANY_VALUE(p.value.int_value) FROM UNNEST(e.event_params) p WHERE p.key = 'physical') AS physical,
    (SELECT ANY_VALUE(p.value.string_value) FROM UNNEST(e.event_params) p WHERE p.key = 'actor') AS actor,
    (SELECT ANY_VALUE(p.value.string_value) FROM UNNEST(e.event_params) p WHERE p.key = 'mode') AS mode,
    LOWER((SELECT ANY_VALUE(p.value.string_value) FROM UNNEST(e.event_params) p WHERE p.key = 'profile')) AS profile,
    (SELECT ANY_VALUE(COALESCE(p.value.double_value, p.value.float_value, CAST(p.value.int_value AS FLOAT64)))
     FROM UNNEST(e.event_params) p WHERE p.key = 'sample_rate') AS sample_rate
  FROM event_rows e JOIN installs i USING (player)
  WHERE e.event_name = 'chain' AND e.utc_day BETWEEN DATE_SUB(data_through, INTERVAL 13 DAY) AND data_through
),
segments AS (
  SELECT player, physical, 1.0 / sample_rate AS weight, IF(age < 14, 'days_1_14', 'day_15_plus') AS phase
  FROM actions
  WHERE age >= 0 AND actor = 'player' AND mode = 'normal' AND profile = 'free'
    AND physical >= 0 AND sample_rate > 0 AND sample_rate <= 1
),
result_counts AS (
  SELECT phase, COUNT(DISTINCT player) AS installs, COUNT(*) AS sampled_swipes, SUM(weight) AS weighted_swipes,
    SAFE_DIVIDE(SUM(IF(physical >= 3, weight, 0)), SUM(weight)) AS physical3_rate,
    IF(phase = 'days_1_14', 0.25, 0.45) AS threshold
  FROM segments GROUP BY phase
)
SELECT *, installs >= 300 AND sampled_swipes >= 1000 AND physical3_rate < threshold AS alert
FROM result_counts ORDER BY phase;
