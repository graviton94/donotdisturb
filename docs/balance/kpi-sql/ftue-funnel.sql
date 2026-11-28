-- GoogleSQL. Replace PROJECT_ID.analytics_123456789 with the Firebase export project and dataset.
-- First 24 hours from first_open. A start means a game_session_start during that window.
-- Columns: stage, eligible, reached, share, threshold, alert.
-- Alert: >=300 starts and buy_ready <75% or completed <60%. Completed and skipped depend on ftue_exit.outcome.
DECLARE data_through DATE DEFAULT DATE_SUB(CURRENT_DATE('UTC'), INTERVAL 4 DAY);
DECLARE scan_start DATE DEFAULT DATE_SUB(data_through, INTERVAL 16 DAY);
WITH event_rows AS (
  SELECT user_pseudo_id AS player, event_name, event_timestamp AS ts,
         DATE(TIMESTAMP_MICROS(event_timestamp), 'UTC') AS utc_day, event_params
  FROM `PROJECT_ID.analytics_123456789.events_*`
  WHERE _TABLE_SUFFIX BETWEEN FORMAT_DATE('%Y%m%d', DATE_SUB(scan_start, INTERVAL 1 DAY))
                        AND FORMAT_DATE('%Y%m%d', DATE_ADD(data_through, INTERVAL 1 DAY))
    AND app_info.id = 'io.github.graviton94.donotdisturb' AND platform = 'ANDROID'
    AND user_pseudo_id IS NOT NULL
    AND event_name IN ('first_open', 'game_session_start', 'ftue_step', 'ftue_exit')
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
starts AS (
  SELECT i.player, i.installed, MIN(e.ts) AS started
  FROM installs i JOIN event_rows e ON e.player = i.player AND e.event_name = 'game_session_start'
    AND e.ts BETWEEN i.installed AND i.installed + 86400000000
  WHERE DATE(TIMESTAMP_MICROS(i.installed), 'UTC') BETWEEN DATE_SUB(data_through, INTERVAL 14 DAY)
                                                    AND DATE_SUB(data_through, INTERVAL 1 DAY)
  GROUP BY i.player, i.installed
),
actions AS (
  SELECT e.player, e.event_name,
         (SELECT ANY_VALUE(p.value.int_value) FROM UNNEST(e.event_params) p WHERE p.key = 'step') AS step,
         (SELECT ANY_VALUE(p.value.string_value) FROM UNNEST(e.event_params) p WHERE p.key = 'outcome') AS outcome
  FROM starts s JOIN event_rows e ON e.player = s.player AND e.ts BETWEEN s.started AND s.installed + 86400000000
  WHERE e.event_name IN ('ftue_step', 'ftue_exit')
),
stages AS (
  SELECT * FROM UNNEST([
    STRUCT(1 AS n, 'intro' AS stage, CAST(NULL AS FLOAT64) AS threshold),
    (2, 'first_burst', NULL), (3, 'next_swipe', NULL), (4, 'buy_ready', 0.75),
    (5, 'shop', NULL), (6, 'first_app_buy', NULL), (9, 'exit_displayed', NULL),
    (10, 'completed', 0.60), (11, 'skipped', NULL)
  ])
),
reached AS (
  SELECT DISTINCT a.player, s.n
  FROM actions a JOIN stages s ON (a.event_name = 'ftue_step' AND a.step = s.n AND s.n <= 9)
    OR (a.event_name = 'ftue_exit' AND ((s.n = 10 AND a.outcome = 'completed') OR (s.n = 11 AND a.outcome = 'skipped')))
),
result_counts AS (
  SELECT s.n, s.stage, s.threshold, COUNT(reached.player) AS reached, (SELECT COUNT(*) FROM starts) AS eligible
  FROM stages s LEFT JOIN reached USING (n) GROUP BY s.n, s.stage, s.threshold
)
SELECT stage, eligible, reached, SAFE_DIVIDE(reached, eligible) AS share, threshold,
       IF(threshold IS NULL, FALSE, eligible >= 300 AND SAFE_DIVIDE(reached, eligible) < threshold) AS alert
FROM result_counts ORDER BY n;
