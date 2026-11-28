-- GoogleSQL. Replace PROJECT_ID.analytics_123456789 with the Firebase export project and dataset.
-- Daily non-pass active installs have a Free or Ads session summary. One impression per attempt_id/install.
-- Columns: utc_day, eligible, viewers, impressions, grants, viewer_rate, grant_rate, viewer_alert, grant_alert.
-- Alert: participation <15% (>=300 eligible) or impression-to-grant <85% (>=100 impressions). A grant can arrive up to 24h later.
DECLARE data_through DATE DEFAULT DATE_SUB(CURRENT_DATE('UTC'), INTERVAL 4 DAY);
DECLARE scan_start DATE DEFAULT DATE_SUB(data_through, INTERVAL 18 DAY);
WITH event_rows AS (
  SELECT user_pseudo_id AS player, event_name, event_timestamp AS ts,
         DATE(TIMESTAMP_MICROS(event_timestamp), 'UTC') AS utc_day, event_params
  FROM `PROJECT_ID.analytics_123456789.events_*`
  WHERE _TABLE_SUFFIX BETWEEN FORMAT_DATE('%Y%m%d', DATE_SUB(scan_start, INTERVAL 1 DAY))
                        AND FORMAT_DATE('%Y%m%d', DATE_ADD(data_through, INTERVAL 1 DAY))
    AND app_info.id = 'io.github.graviton94.donotdisturb' AND platform = 'ANDROID'
    AND user_pseudo_id IS NOT NULL
    AND event_name IN ('game_session_start', 'session_summary', 'ad_impression', 'ad_grant')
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
    LOWER((SELECT ANY_VALUE(p.value.string_value) FROM UNNEST(event_params) p WHERE p.key = 'profile')) AS profile,
    (SELECT ANY_VALUE(p.value.string_value) FROM UNNEST(event_params) p WHERE p.key = 'attempt_id') AS attempt_id,
    (SELECT ANY_VALUE(p.value.string_value) FROM UNNEST(event_params) p WHERE p.key = 'outcome') AS outcome
  FROM event_rows
),
starts AS (
  SELECT player, session_id, MIN(utc_day) AS utc_day
  FROM events WHERE event_name = 'game_session_start' AND NULLIF(session_id, '') IS NOT NULL
  GROUP BY player, session_id
),
eligible AS (
  SELECT DISTINCT e.player, COALESCE(s.utc_day, e.utc_day) AS utc_day
  FROM events e LEFT JOIN starts s USING (player, session_id)
  WHERE e.event_name = 'session_summary' AND e.profile IN ('free', 'ads')
),
impressions AS (
  SELECT player, attempt_id, utc_day, ts FROM events
  WHERE event_name = 'ad_impression' AND NULLIF(attempt_id, '') IS NOT NULL
  QUALIFY ROW_NUMBER() OVER (PARTITION BY player, attempt_id ORDER BY ts) = 1
),
grants AS (
  SELECT i.player, i.attempt_id, COUNT(g.player) > 0 AS paid
  FROM impressions i LEFT JOIN events g ON g.player = i.player AND g.attempt_id = i.attempt_id
    AND g.event_name = 'ad_grant' AND g.outcome = 'granted' AND g.ts BETWEEN i.ts AND i.ts + 86400000000
  GROUP BY i.player, i.attempt_id
),
result_counts AS (
  SELECT d.utc_day, COUNT(DISTINCT d.player) AS eligible, COUNT(DISTINCT i.player) AS viewers,
    COUNT(i.attempt_id) AS impressions, COUNTIF(g.paid) AS grants
  FROM eligible d LEFT JOIN impressions i USING (player, utc_day)
  LEFT JOIN grants g ON g.player = i.player AND g.attempt_id = i.attempt_id
  WHERE d.utc_day BETWEEN DATE_SUB(data_through, INTERVAL 14 DAY) AND DATE_SUB(data_through, INTERVAL 1 DAY)
  GROUP BY d.utc_day
)
SELECT *, SAFE_DIVIDE(viewers, eligible) AS viewer_rate, SAFE_DIVIDE(grants, impressions) AS grant_rate,
       eligible >= 300 AND SAFE_DIVIDE(viewers, eligible) < 0.15 AS viewer_alert,
       impressions >= 100 AND SAFE_DIVIDE(grants, impressions) < 0.85 AS grant_alert
FROM result_counts ORDER BY utc_day;
