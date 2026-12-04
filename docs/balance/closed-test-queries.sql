-- GoogleSQL. Replace PROJECT_ID.analytics_123456789 and set the cohort and dates below.
-- Daily Firebase export events_YYYYMMDD, Android package io.github.graviton94.donotdisturb.
-- Output: metric, profile, samples, installs, eligible_installs, value, p90, status.
-- Time values are seconds except sync metrics (days). Shares are fractions. See closed-test-metrics.md §3.
-- Opening quantiles use nearest rank on observed outcomes. Denominators and right-censor rules are documented.
WITH settings AS (
  SELECT 'closed-01' AS cohort, DATE '2026-12-04' AS scan_from, DATE '2027-01-31' AS scan_to
),
firebase AS (
  SELECT user_pseudo_id AS player, event_name AS name, event_timestamp AS ts,
    (SELECT AS STRUCT
      MAX(IF(key = 'ct_cohort', value.string_value, NULL)) AS cohort,
      MAX(IF(key = 'mode', value.string_value, NULL)) AS mode,
      MAX(IF(key = 'session_id', value.string_value, NULL)) AS sid,
      MAX(IF(key = 'input_ready_elapsed_ms', value.int_value, NULL)) AS ready_ms,
      MAX(IF(key = 'input_ready_ms', value.int_value, NULL)) AS summary_ready_ms,
      MAX(IF(key = 'source', value.string_value, NULL)) AS level_source,
      MAX(IF(key = 'offer_id', value.int_value, NULL)) AS offer_id,
      MAX(IF(key = 'result', value.string_value, NULL)) AS tap_result,
      MAX(IF(key = 'gap_id', value.int_value, NULL)) AS gap_id,
      MAX(IF(key = 'gap_ms', value.int_value, NULL)) AS gap_ms,
      MAX(IF(key = 'reward_only_ms', value.int_value, NULL)) AS reward_only_ms,
      MAX(IF(key = 'sync_no', value.int_value, NULL)) AS sync_no,
      MAX(IF(key = 'interval_ms', value.int_value, NULL)) AS interval_ms,
      MAX(IF(key = 'profile', value.string_value, NULL)) AS profile
      FROM UNNEST(event_params)) AS p
  FROM `PROJECT_ID.analytics_123456789.events_*`, settings
  WHERE _TABLE_SUFFIX BETWEEN FORMAT_DATE('%Y%m%d', scan_from) AND FORMAT_DATE('%Y%m%d', scan_to)
    AND app_info.id = 'io.github.graviton94.donotdisturb' AND platform = 'ANDROID'
    AND user_pseudo_id IS NOT NULL
    AND event_name IN ('first_open', 'game_session_start', 'session_summary', 'first_swipe',
      'level_up', 'ct_app_buy', 'app_first_buy', 'ct_upgrade_buy', 'ct_progress_buy', 'ct_fever_start',
      'reset', 'sync', 'ct_next_action_shown', 'ct_next_action_tapped', 'ct_idle_gap', 'ct_reward_shown', 'ct_reward_claimed')
    AND NOT EXISTS (SELECT 1 FROM UNNEST(event_params) AS x
      WHERE (x.key = 'debug_mode' AND x.value.int_value = 1)
         OR (x.key = 'traffic_type' AND x.value.string_value = 'internal'))
),
events AS (
  SELECT DISTINCT player, name, ts, p.* EXCEPT (ready_ms, summary_ready_ms),
    COALESCE(p.ready_ms, p.summary_ready_ms) AS ready_ms
  FROM firebase, settings
  WHERE name = 'first_open' OR p.cohort = settings.cohort
),
-- BEGIN METRICS: the fixture feeds these same CTEs with flattened Firebase rows.
install_dates AS (
  SELECT player, MIN(ts) AS first_open_ts FROM events WHERE name = 'first_open' GROUP BY player
),
normal AS (
  SELECT * FROM events WHERE name != 'first_open' AND mode = 'normal' AND sid IS NOT NULL AND ready_ms >= 0
),
session_bounds AS (
  SELECT player, sid, MIN(ts) AS start_ts,
    COALESCE(MIN(IF(name = 'game_session_start', ready_ms, NULL)), MIN(ready_ms)) AS start_ms,
    MAX(ready_ms) AS end_ms
  FROM normal GROUP BY player, sid
),
session_axis AS (
  SELECT *, COALESCE(SUM(GREATEST(0, end_ms - start_ms)) OVER (
    PARTITION BY player ORDER BY start_ts, sid ROWS BETWEEN UNBOUNDED PRECEDING AND 1 PRECEDING), 0) AS prior_ms
  FROM session_bounds
),
ordered AS (
  SELECT n.*, a.prior_ms + GREATEST(0, n.ready_ms - a.start_ms) AS axis_ms,
    a.prior_ms + GREATEST(0, a.end_ms - a.start_ms) AS session_end_ms
  FROM normal n JOIN session_axis a USING (player, sid)
),
first_swipes AS (
  SELECT player, ts AS swipe_ts, axis_ms AS first_ms
  FROM ordered WHERE name = 'first_swipe'
  QUALIFY ROW_NUMBER() OVER (PARTITION BY player ORDER BY ts, axis_ms, sid) = 1
),
windows AS (
  SELECT f.player, f.swipe_ts, f.first_ms, LEAST(f.first_ms + 600000, MAX(e.axis_ms)) AS end_ms
  FROM first_swipes f JOIN ordered e ON e.player = f.player AND e.ts >= f.swipe_ts
  GROUP BY f.player, f.swipe_ts, f.first_ms
),
opening_events AS (
  SELECT e.*, w.first_ms, w.end_ms AS opening_end_ms
  FROM ordered e JOIN windows w ON w.player = e.player AND e.ts >= w.swipe_ts
    AND e.axis_ms BETWEEN w.first_ms AND w.end_ms
),
progress_points AS (
  SELECT player, first_ms AS point FROM windows
  UNION DISTINCT SELECT player, end_ms FROM windows
  UNION DISTINCT
  SELECT player, axis_ms FROM opening_events
  WHERE name IN ('ct_app_buy', 'app_first_buy', 'ct_upgrade_buy', 'ct_progress_buy', 'ct_fever_start', 'reset', 'sync')
     OR (name = 'level_up' AND level_source = 'swipe')
),
gap_points AS (
  SELECT player, point - LAG(point) OVER (PARTITION BY player ORDER BY point) AS gap_ms
  FROM progress_points
),
longest AS (
  SELECT player, MAX(gap_ms) AS longest_ms
  FROM gap_points WHERE gap_ms IS NOT NULL GROUP BY player
),
offers AS (
  SELECT player, sid, offer_id, ts, axis_ms, LEAST(opening_end_ms, session_end_ms) AS last_seen_ms
  FROM opening_events WHERE name = 'ct_next_action_shown' AND offer_id IS NOT NULL
  QUALIFY ROW_NUMBER() OVER (PARTITION BY player, sid, offer_id ORDER BY ts, axis_ms) = 1
),
offer_outcomes AS (
  SELECT o.player, o.sid, o.offer_id, o.last_seen_ms - o.axis_ms AS observed_ms,
    MIN(t.axis_ms - o.axis_ms) AS click_ms
  FROM offers o LEFT JOIN opening_events t
    ON t.player = o.player AND t.sid = o.sid AND t.offer_id = o.offer_id
    AND t.name = 'ct_next_action_tapped' AND t.tap_result IN ('ok', 'opened')
    AND t.ts >= o.ts AND t.axis_ms >= o.axis_ms
  GROUP BY o.player, o.sid, o.offer_id, o.last_seen_ms, o.axis_ms
),
gap_checkpoints AS (
  SELECT e.player, e.gap_ms, LEAST(e.gap_ms, GREATEST(0, e.reward_only_ms)) AS reward_only_ms
  FROM ordered e JOIN windows w ON e.player = w.player AND e.ts >= w.swipe_ts
  WHERE e.name = 'ct_idle_gap' AND e.gap_id IS NOT NULL AND e.gap_ms > 60000
    AND e.reward_only_ms IS NOT NULL AND e.axis_ms - e.gap_ms >= w.first_ms
    AND e.axis_ms <= w.end_ms + IF(w.end_ms = w.first_ms + 600000, 1000, 0)
  QUALIFY ROW_NUMBER() OVER (PARTITION BY e.player, e.axis_ms - e.gap_ms ORDER BY e.gap_ms DESC, e.ts DESC) = 1
),
first_steps AS (
  SELECT player,
    MIN(IF(name IN ('ct_app_buy', 'app_first_buy'), axis_ms - first_ms, NULL)) AS app_ms,
    MIN(IF(name = 'ct_upgrade_buy', axis_ms - first_ms, NULL)) AS upgrade_ms,
    MIN(IF(name = 'ct_fever_start', axis_ms - first_ms, NULL)) AS fever_ms
  FROM opening_events GROUP BY player
),
profiles AS (
  SELECT player, sid, profile FROM normal WHERE name = 'session_summary' AND NULLIF(profile, '') IS NOT NULL
  QUALIFY ROW_NUMBER() OVER (PARTITION BY player, sid ORDER BY ts DESC, ready_ms DESC, profile) = 1
),
syncs AS (
  SELECT e.player, e.ts, e.sync_no, e.interval_ms, COALESCE(p.profile, 'unknown') AS profile
  FROM normal e LEFT JOIN profiles p USING (player, sid)
  WHERE e.name = 'sync' AND e.sync_no >= 1
  QUALIFY ROW_NUMBER() OVER (PARTITION BY e.player, e.sync_no ORDER BY e.ts, e.sid) = 1
),
time_observations AS (
  SELECT 'opening_longest_gap_p90' AS metric, 'all' AS profile, player, longest_ms / 1000.0 AS value FROM longest
  UNION ALL SELECT 'offer_click_p90', 'all', player, click_ms / 1000.0 FROM offer_outcomes WHERE click_ms IS NOT NULL
  UNION ALL SELECT 'first_app_p90', 'all', player, app_ms / 1000.0 FROM first_steps WHERE app_ms IS NOT NULL
  UNION ALL SELECT 'first_upgrade_p90', 'all', player, upgrade_ms / 1000.0 FROM first_steps WHERE upgrade_ms IS NOT NULL
  UNION ALL SELECT 'first_fever_p90', 'all', player, fever_ms / 1000.0 FROM first_steps WHERE fever_ms IS NOT NULL
  UNION ALL SELECT 'first_sync_days', 'all', s.player, (s.ts - i.first_open_ts) / 86400000000.0
    FROM syncs s JOIN install_dates i USING (player) WHERE s.sync_no = 1 AND s.ts >= i.first_open_ts
  UNION ALL SELECT 'repeat_sync_days', profile, player, interval_ms / 86400000.0
    FROM syncs WHERE sync_no >= 2 AND interval_ms > 0
),
time_size AS (
  SELECT metric, profile, COUNT(*) AS samples, COUNT(DISTINCT player) AS installs
  FROM time_observations GROUP BY metric, profile
),
time_values AS (
  SELECT DISTINCT metric, profile,
    PERCENTILE_DISC(value, 0.5) OVER (PARTITION BY metric, profile) AS p50,
    PERCENTILE_DISC(value, 0.9) OVER (PARTITION BY metric, profile) AS p90
  FROM time_observations
),
ratio_observations AS (
  SELECT 'opening_gap_over120_share' AS metric, player, IF(longest_ms > 120000, 1, 0) AS top, 1 AS bottom FROM longest
  UNION ALL SELECT 'offer_no_valid_click_60_share', player, IF(click_ms <= 60000, 0, 1), 1 FROM offer_outcomes
    WHERE observed_ms >= 60000 OR click_ms <= 60000
  UNION ALL SELECT 'reward_only_gap_share', player, reward_only_ms, gap_ms FROM gap_checkpoints
),
ratio_values AS (
  SELECT metric, 'all' AS profile, COUNT(*) AS samples, COUNT(DISTINCT player) AS installs,
    SUM(top) / NULLIF(SUM(bottom), 0) AS value FROM ratio_observations GROUP BY metric
),
definitions AS (
  SELECT 'opening_longest_gap_p90' AS metric, 60.0 AS good, 120.0 AS warn
  UNION ALL SELECT 'opening_gap_over120_share', 0.10, 0.25
  UNION ALL SELECT 'offer_click_p90', 20.0, 45.0
  UNION ALL SELECT 'offer_no_valid_click_60_share', 0.20, 0.40
  UNION ALL SELECT 'reward_only_gap_share', 0.10, 0.25
  UNION ALL SELECT 'first_app_p90', 45.0, 90.0
  UNION ALL SELECT 'first_upgrade_p90', 60.0, 120.0
  UNION ALL SELECT 'first_fever_p90', 300.0, 420.0
  UNION ALL SELECT 'first_sync_days', NULL, NULL
  UNION ALL SELECT 'repeat_sync_days', NULL, NULL
),
segments AS (
  SELECT metric, 'all' AS profile FROM definitions WHERE metric != 'repeat_sync_days'
  UNION DISTINCT SELECT 'repeat_sync_days', profile FROM time_size WHERE metric = 'repeat_sync_days'
  UNION DISTINCT SELECT 'repeat_sync_days', 'unknown' WHERE NOT EXISTS (SELECT 1 FROM time_size WHERE metric = 'repeat_sync_days')
),
cohort_sizes AS (
  SELECT (SELECT COUNT(*) FROM windows) AS opening_installs,
    (SELECT COUNT(DISTINCT i.player) FROM install_dates i JOIN normal n USING (player)) AS cohort_installs
),
values_with_sizes AS (
  SELECT seg.metric, seg.profile, COALESCE(t.samples, r.samples, 0) AS samples,
    COALESCE(t.installs, r.installs, 0) AS installs,
    CASE WHEN seg.metric = 'first_sync_days' THEN c.cohort_installs
         WHEN seg.metric = 'repeat_sync_days' THEN NULL
         ELSE c.opening_installs END AS eligible_installs,
    CASE WHEN seg.metric IN ('first_sync_days', 'repeat_sync_days') THEN v.p50 ELSE COALESCE(v.p90, r.value) END AS value,
    v.p90, d.good, d.warn
  FROM segments seg JOIN definitions d USING (metric)
  LEFT JOIN time_size t USING (metric, profile)
  LEFT JOIN time_values v USING (metric, profile)
  LEFT JOIN ratio_values r USING (metric, profile)
  CROSS JOIN cohort_sizes c
)
SELECT metric, profile, samples, installs, eligible_installs, value, p90,
  CASE
    WHEN value IS NULL OR (CASE WHEN metric = 'repeat_sync_days' THEN samples ELSE installs END) < 10 THEN 'insufficient'
    WHEN metric = 'first_sync_days' AND (value < 14 OR value > 49) THEN 'problem'
    WHEN metric = 'first_sync_days' AND (value < 21 OR value > 42) THEN 'warning'
    WHEN metric = 'repeat_sync_days' AND (value < 2 OR value > 8 OR p90 > 10) THEN 'problem'
    WHEN metric = 'repeat_sync_days' AND (value < 3 OR value > 7 OR p90 > 9) THEN 'warning'
    WHEN value > warn THEN 'problem'
    WHEN value > good THEN 'warning'
    ELSE 'normal'
  END AS status
FROM values_with_sizes
ORDER BY metric, profile;
