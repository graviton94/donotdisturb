-- GoogleSQL. Replace PROJECT_ID.analytics_123456789 with the Firebase export project and dataset.
-- First seven UTC install cohorts from @launch_day (DATE). Observe their first 7 days.
-- Measure inter-event gaps in cumulative game foreground time; closed/checkpointed summaries stitch sessions.
-- Columns: band, cohort_installs, coverage_installs, gaps, p90_seconds, limit_seconds, provisional, alert, response.
-- Alert: >=300 covered installs and p90 >60s in 0–10m or >180s in 10–30m. 30–60m is observable without an alert.
-- Supply session_id/foreground_elapsed_ms/mode on each progression event. Set outcome mode to normal for ordinary play.
DECLARE launch_day DATE DEFAULT @launch_day;
DECLARE data_through DATE DEFAULT LEAST(DATE_SUB(CURRENT_DATE('UTC'), INTERVAL 1 DAY), DATE_ADD(launch_day, INTERVAL 13 DAY));
DECLARE scan_start DATE DEFAULT launch_day;
WITH event_rows AS (
  SELECT user_pseudo_id AS player, event_name, event_timestamp AS ts,
         DATE(TIMESTAMP_MICROS(event_timestamp), 'UTC') AS utc_day, event_params
  FROM `PROJECT_ID.analytics_123456789.events_*`
  WHERE _TABLE_SUFFIX BETWEEN FORMAT_DATE('%Y%m%d', DATE_SUB(scan_start, INTERVAL 1 DAY))
                        AND FORMAT_DATE('%Y%m%d', DATE_ADD(data_through, INTERVAL 1 DAY))
    AND app_info.id = 'io.github.graviton94.donotdisturb' AND platform = 'ANDROID'
    AND user_pseudo_id IS NOT NULL
    AND event_name IN ('first_open', 'game_session_start', 'session_summary', 'level_up', 'app_first_buy')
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
    (SELECT ANY_VALUE(p.value.int_value) FROM UNNEST(event_params) p WHERE p.key = 'foreground_ms') AS duration_ms,
    (SELECT ANY_VALUE(p.value.int_value) FROM UNNEST(event_params) p WHERE p.key = 'foreground_elapsed_ms') AS elapsed_ms,
    (SELECT ANY_VALUE(p.value.string_value) FROM UNNEST(event_params) p WHERE p.key = 'mode') AS mode
  FROM event_rows
),
installs AS (
  SELECT player, MIN(ts) AS installed FROM events
  WHERE event_name = 'first_open' AND utc_day < DATE_ADD(launch_day, INTERVAL 7 DAY)
  GROUP BY player
),
starts AS (
  SELECT i.player, e.session_id, i.installed, MIN(e.ts) AS started
  FROM installs i JOIN events e ON e.player = i.player AND e.event_name = 'game_session_start'
    AND e.ts >= i.installed AND e.ts < i.installed + 604800000000
  WHERE NULLIF(e.session_id, '') IS NOT NULL
  GROUP BY i.player, e.session_id, i.installed
),
closed AS (
  SELECT s.player, s.session_id, s.started, s.installed, e.duration_ms
  FROM starts s JOIN events e ON e.player = s.player AND e.session_id = s.session_id
    AND e.event_name = 'session_summary' AND e.ts >= s.started AND e.ts < s.installed + 604800000000
    AND e.duration_ms >= 0
  QUALIFY ROW_NUMBER() OVER (PARTITION BY s.player, s.session_id ORDER BY e.ts DESC) = 1
),
offsets AS (
  SELECT *,
    COALESCE(SUM(duration_ms) OVER (PARTITION BY player ORDER BY started, session_id
      ROWS BETWEEN UNBOUNDED PRECEDING AND 1 PRECEDING), 0) AS offset_ms
  FROM closed
),
total AS (
  SELECT player, SUM(duration_ms) AS covered_ms FROM offsets GROUP BY player
),
progress AS (
  SELECT DISTINCT s.player, s.offset_ms + e.elapsed_ms AS point_ms
  FROM offsets s JOIN events e ON e.player = s.player AND e.session_id = s.session_id
    AND e.ts >= s.started AND e.ts < s.installed + 604800000000
  WHERE e.event_name IN ('level_up', 'app_first_buy') AND e.mode = 'normal'
    AND e.elapsed_ms BETWEEN 0 AND s.duration_ms
),
bands AS (
  SELECT * FROM UNNEST([
    STRUCT('00-10' AS band, 0 AS lo, 600000 AS hi, 60 AS limit_seconds),
    ('10-30', 600000, 1800000, 180), ('30-60', 1800000, 3600000, NULL)
  ])
),
eligible AS (
  SELECT t.player, b.* FROM total t JOIN bands b ON t.covered_ms >= b.hi
),
points AS (
  SELECT player, band, lo AS point_ms FROM eligible
  UNION DISTINCT SELECT player, band, hi FROM eligible
  UNION DISTINCT SELECT e.player, e.band, p.point_ms FROM eligible e JOIN progress p USING (player)
    WHERE p.point_ms > e.lo AND p.point_ms < e.hi
),
intervals AS (
  SELECT band, player, point_ms - LAG(point_ms) OVER (PARTITION BY player, band ORDER BY point_ms) AS gap_ms
  FROM points
),
summary AS (
  SELECT band, COUNT(*) OVER w AS gaps, COUNT(DISTINCT player) OVER w AS coverage_installs,
         PERCENTILE_DISC(gap_ms, 0.90) OVER w / 1000 AS p90_seconds
  FROM intervals WHERE gap_ms IS NOT NULL
  QUALIFY ROW_NUMBER() OVER (PARTITION BY band ORDER BY player, gap_ms) = 1
  WINDOW w AS (PARTITION BY band)
),
final AS (
  SELECT b.band, (SELECT COUNT(*) FROM installs) AS cohort_installs, COALESCE(s.coverage_installs, 0) AS coverage_installs,
    COALESCE(s.gaps, 0) AS gaps, s.p90_seconds, b.limit_seconds, data_through >= DATE_SUB(CURRENT_DATE('UTC'), INTERVAL 3 DAY) AS provisional,
    COALESCE(s.coverage_installs >= 300 AND s.p90_seconds > b.limit_seconds, FALSE) AS alert
  FROM bands b LEFT JOIN summary s USING (band)
)
SELECT *, CASE
  WHEN alert AND band = '00-10' THEN 'check FTUE; pilot 990 only if first memo upgrade is the bottleneck'
  WHEN alert AND band = '10-30' THEN 'retain 1000; inspect unlocks, app purchases, and goal visibility'
  ELSE 'observe'
END AS response
FROM final ORDER BY band;
