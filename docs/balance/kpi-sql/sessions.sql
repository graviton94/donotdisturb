-- GoogleSQL. Replace PROJECT_ID.analytics_123456789 with the Firebase export project and dataset.
-- Starts provide session counts. Latest valid matching summary provides length. Day is the UTC start day.
-- Columns: utc_day, installs, sessions, summarized, p50/p90_sessions, p50/p90_foreground_seconds,
-- p50_active_seconds, frequency_alert, length_alert.
-- Alert: >=300 installs and p50 <=1 session, or >=300 summaries and p50 foreground <180 seconds.
DECLARE data_through DATE DEFAULT DATE_SUB(CURRENT_DATE('UTC'), INTERVAL 4 DAY);
DECLARE scan_start DATE DEFAULT DATE_SUB(data_through, INTERVAL 17 DAY);
WITH event_rows AS (
  SELECT user_pseudo_id AS player, event_name, event_timestamp AS ts,
         DATE(TIMESTAMP_MICROS(event_timestamp), 'UTC') AS utc_day, event_params
  FROM `PROJECT_ID.analytics_123456789.events_*`
  WHERE _TABLE_SUFFIX BETWEEN FORMAT_DATE('%Y%m%d', DATE_SUB(scan_start, INTERVAL 1 DAY))
                        AND FORMAT_DATE('%Y%m%d', DATE_ADD(data_through, INTERVAL 1 DAY))
    AND app_info.id = 'io.github.graviton94.donotdisturb' AND platform = 'ANDROID'
    AND user_pseudo_id IS NOT NULL
    AND event_name IN ('game_session_start', 'session_summary')
    AND DATE(TIMESTAMP_MICROS(event_timestamp), 'UTC') BETWEEN scan_start AND data_through
    AND NOT EXISTS (
      SELECT 1 FROM UNNEST(event_params) AS p
      WHERE (p.key = 'debug_mode' AND p.value.int_value = 1)
         OR (p.key = 'traffic_type' AND p.value.string_value = 'internal')
    )
),
events AS (
  SELECT *,
    (SELECT ANY_VALUE(p.value.string_value) FROM UNNEST(event_params) p WHERE p.key = 'session_id') AS session_id,
    (SELECT ANY_VALUE(p.value.int_value) FROM UNNEST(event_params) p WHERE p.key = 'foreground_ms') AS foreground_ms,
    (SELECT ANY_VALUE(p.value.int_value) FROM UNNEST(event_params) p WHERE p.key = 'active_ms') AS active_ms
  FROM event_rows
),
starts AS (
  SELECT player, session_id, MIN(ts) AS started, MIN(utc_day) AS utc_day
  FROM events WHERE event_name = 'game_session_start' AND NULLIF(session_id, '') IS NOT NULL
  GROUP BY player, session_id
),
completed AS (
  SELECT s.player, s.session_id, s.utc_day, e.foreground_ms, e.active_ms
  FROM starts s LEFT JOIN events e ON e.player = s.player AND e.session_id = s.session_id
    AND e.event_name = 'session_summary' AND e.ts >= s.started AND e.foreground_ms >= 0
    AND e.active_ms BETWEEN 0 AND e.foreground_ms
  WHERE s.utc_day BETWEEN DATE_SUB(data_through, INTERVAL 14 DAY) AND DATE_SUB(data_through, INTERVAL 1 DAY)
  QUALIFY ROW_NUMBER() OVER (PARTITION BY s.player, s.session_id ORDER BY e.ts DESC) = 1
),
per_install AS (
  SELECT utc_day, player, COUNT(*) AS sessions FROM completed GROUP BY utc_day, player
),
frequencies AS (
  SELECT utc_day, COUNT(*) OVER w AS installs, SUM(sessions) OVER w AS sessions,
    PERCENTILE_DISC(sessions, 0.50) OVER w AS p50_sessions, PERCENTILE_DISC(sessions, 0.90) OVER w AS p90_sessions
  FROM per_install
  QUALIFY ROW_NUMBER() OVER (PARTITION BY utc_day ORDER BY player) = 1
  WINDOW w AS (PARTITION BY utc_day)
),
lengths AS (
  SELECT utc_day, COUNT(foreground_ms) OVER w AS summarized,
    PERCENTILE_DISC(foreground_ms, 0.50) OVER w / 1000 AS p50_foreground_seconds,
    PERCENTILE_DISC(foreground_ms, 0.90) OVER w / 1000 AS p90_foreground_seconds,
    PERCENTILE_DISC(active_ms, 0.50) OVER w / 1000 AS p50_active_seconds
  FROM completed
  QUALIFY ROW_NUMBER() OVER (PARTITION BY utc_day ORDER BY player, session_id) = 1
  WINDOW w AS (PARTITION BY utc_day)
)
SELECT f.*, l.summarized, l.p50_foreground_seconds, l.p90_foreground_seconds, l.p50_active_seconds,
  f.installs >= 300 AND f.p50_sessions <= 1 AS frequency_alert,
  l.summarized >= 300 AND l.p50_foreground_seconds < 180 AS length_alert
FROM frequencies f JOIN lengths l USING (utc_day) ORDER BY utc_day;
