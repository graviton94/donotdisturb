-- GoogleSQL. Replace PROJECT_ID.analytics_123456789 with the Firebase export project and dataset.
-- First T6 purchase and pre-Lv76 content gaps across 42-day mature cohorts, Free only.
-- Columns: installs, bought_t6, t6_median_days, t6_p90_days, over_34_5_share, gap_installs, gap_median_days, gap_p90_days, tier_alert, gap_alert.
-- Alert: >=300 installs and T6 median >28.1d or >10% missed 34.50d (including non-finishers).
-- Gap alert: >=300 installs with content telemetry and gap median >7.1d or p90 >9.1d. Require content_unlock telemetry.
DECLARE data_through DATE DEFAULT DATE_SUB(CURRENT_DATE('UTC'), INTERVAL 4 DAY);
DECLARE scan_start DATE DEFAULT DATE_SUB(data_through, INTERVAL 59 DAY);
WITH event_rows AS (
  SELECT user_pseudo_id AS player, event_name, event_timestamp AS ts,
         DATE(TIMESTAMP_MICROS(event_timestamp), 'UTC') AS utc_day, event_params
  FROM `PROJECT_ID.analytics_123456789.events_*`
  WHERE _TABLE_SUFFIX BETWEEN FORMAT_DATE('%Y%m%d', DATE_SUB(scan_start, INTERVAL 1 DAY))
                        AND FORMAT_DATE('%Y%m%d', DATE_ADD(data_through, INTERVAL 1 DAY))
    AND app_info.id = 'io.github.graviton94.donotdisturb' AND platform = 'ANDROID'
    AND user_pseudo_id IS NOT NULL
    AND event_name IN ('first_open', 'game_session_start', 'session_summary', 'app_first_buy', 'content_unlock', 'level_up')
    AND DATE(TIMESTAMP_MICROS(event_timestamp), 'UTC') BETWEEN scan_start AND data_through
    AND NOT EXISTS (
      SELECT 1 FROM UNNEST(event_params) AS p
      WHERE (p.key = 'debug_mode' AND p.value.int_value = 1)
         OR (p.key = 'traffic_type' AND p.value.string_value = 'internal')
    )
),
events AS (
  SELECT *,
    (SELECT ANY_VALUE(p.value.int_value) FROM UNNEST(event_params) p WHERE p.key = 'tier') AS tier,
    (SELECT ANY_VALUE(p.value.int_value) FROM UNNEST(event_params) p WHERE p.key = 'highest') AS highest,
    LOWER((SELECT ANY_VALUE(p.value.string_value) FROM UNNEST(event_params) p WHERE p.key = 'profile')) AS profile,
    (SELECT ANY_VALUE(p.value.string_value) FROM UNNEST(event_params) p WHERE p.key = 'mode') AS mode,
    (SELECT ANY_VALUE(p.value.string_value) FROM UNNEST(event_params) p WHERE p.key = 'id') AS content_id
  FROM event_rows
),
installs AS (
  SELECT player, MIN(ts) AS installed FROM events WHERE event_name = 'first_open' GROUP BY player
),
starts AS (
  SELECT i.player, MIN(e.ts) AS started
  FROM installs i JOIN events e ON e.player = i.player AND e.event_name = 'game_session_start'
    AND e.ts BETWEEN i.installed AND i.installed + 86400000000
  WHERE DATE(TIMESTAMP_MICROS(i.installed), 'UTC') BETWEEN DATE_SUB(data_through, INTERVAL 56 DAY)
                                                    AND DATE_SUB(data_through, INTERVAL 43 DAY)
  GROUP BY i.player
),
free AS (
  SELECT s.player, s.started,
    MIN(IF(e.event_name = 'app_first_buy' AND e.mode = 'normal' AND e.tier = 6, e.ts, NULL)) AS tier6,
    COALESCE(MIN(IF(e.event_name = 'level_up' AND e.mode = 'normal' AND e.highest >= 76, e.ts, NULL)),
             s.started + 3628800000000) AS end_at
  FROM starts s JOIN events e ON e.player = s.player AND e.ts BETWEEN s.started AND s.started + 3628800000000
  GROUP BY s.player, s.started
  HAVING COUNTIF(e.event_name = 'session_summary' AND e.profile = 'free') > 0
     AND COUNTIF(e.event_name = 'session_summary' AND e.profile IS NOT NULL AND e.profile != 'free') = 0
),
unlock_times AS (
  SELECT f.player, MIN(e.ts) AS unlocked FROM free f JOIN events e
    ON e.player = f.player AND e.ts BETWEEN f.started AND f.end_at
  WHERE e.event_name = 'content_unlock' AND e.mode = 'normal' AND NULLIF(e.content_id, '') IS NOT NULL
  GROUP BY f.player, e.content_id
),
observed AS (SELECT DISTINCT player FROM unlock_times),
points AS (
  SELECT player, unlocked AS t FROM unlock_times
  UNION DISTINCT SELECT player, started FROM free JOIN observed USING (player)
  UNION DISTINCT SELECT player, end_at FROM free JOIN observed USING (player)
),
intervals AS (
  SELECT player, t - LAG(t) OVER (PARTITION BY player ORDER BY t) AS gap FROM points
),
longest AS (
  SELECT player, MAX(gap) / 86400000000 AS gap_days FROM intervals GROUP BY player
),
measurements AS (
  SELECT f.player, (f.tier6 - f.started) / 86400000000 AS t6_days, l.gap_days
  FROM free f LEFT JOIN longest l USING (player)
),
summary AS (
  SELECT COUNT(*) OVER () AS installs, COUNT(t6_days) OVER () AS bought_t6,
    PERCENTILE_DISC(t6_days, 0.50) OVER () AS t6_median_days,
    PERCENTILE_DISC(t6_days, 0.90) OVER () AS t6_p90_days,
    SAFE_DIVIDE(COUNTIF(t6_days IS NULL OR t6_days > 34.5) OVER (), COUNT(*) OVER ()) AS over_34_5_share,
    COUNT(gap_days) OVER () AS gap_installs,
    PERCENTILE_DISC(gap_days, 0.50) OVER () AS gap_median_days,
    PERCENTILE_DISC(gap_days, 0.90) OVER () AS gap_p90_days
  FROM measurements
  QUALIFY ROW_NUMBER() OVER (ORDER BY player) = 1
)
SELECT *, installs >= 300 AND (t6_median_days > 28.1 OR over_34_5_share > 0.10) AS tier_alert,
       gap_installs >= 300 AND (gap_median_days > 7.1 OR gap_p90_days > 9.1) AS gap_alert
FROM summary;
