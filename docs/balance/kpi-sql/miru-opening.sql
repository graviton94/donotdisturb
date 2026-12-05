-- GoogleSQL. Replace PROJECT_ID.analytics_123456789. Use the closed-test build cohort and complete export dates.
-- Each row contains an observed count and its denominator, a value, and a unit (share or seconds).
-- Late returns are eligible only when the daily export covers the entire 24-hour follow-up.
WITH settings AS (
  SELECT 'closed-01' AS cohort, DATE '2026-12-04' AS scan_from, DATE_SUB(CURRENT_DATE(), INTERVAL 1 DAY) AS scan_to
),
firebase AS (
  SELECT user_pseudo_id AS player, event_name AS name, event_timestamp AS ts,
    (SELECT AS STRUCT
      MAX(IF(key = 'ct_cohort', value.string_value, NULL)) AS cohort,
      MAX(IF(key = 'flow', value.string_value, NULL)) AS flow,
      MAX(IF(key = 'mode', value.string_value, NULL)) AS mode,
      MAX(IF(key = 'session_id', value.string_value, NULL)) AS sid,
      MAX(IF(key = 'step_id', value.string_value, NULL)) AS step,
      MAX(IF(key = 'foreground_elapsed_ms', value.int_value, NULL)) AS foreground_ms,
      MAX(IF(key = 'install_input_ms', value.int_value, NULL)) AS install_input_ms,
      MAX(IF(key = 'stage', value.string_value, NULL)) AS stage,
      MAX(IF(key = 'kind', value.string_value, NULL)) AS kind,
      MAX(IF(key = 'result', value.string_value, NULL)) AS result
      FROM UNNEST(event_params)) AS p
  FROM `PROJECT_ID.analytics_123456789.events_*`, settings
  WHERE _TABLE_SUFFIX BETWEEN FORMAT_DATE('%Y%m%d', scan_from) AND FORMAT_DATE('%Y%m%d', scan_to)
    AND app_info.id = 'io.github.graviton94.donotdisturb' AND platform = 'ANDROID'
    AND user_pseudo_id IS NOT NULL
    AND event_name IN ('ftue_step', 'ftue_exit', 'first_swipe', 'game_session_start',
      'ct_miru_notice_choice', 'ct_miru_reminder', 'ct_miru_battery_help', 'ct_miru_foreground')
    AND NOT EXISTS (SELECT 1 FROM UNNEST(event_params) AS x
      WHERE (x.key = 'debug_mode' AND x.value.int_value = 1)
         OR (x.key = 'traffic_type' AND x.value.string_value = 'internal'))
),
events AS (
  SELECT DISTINCT player, name, ts, p.*
  FROM firebase, settings
  WHERE p.cohort = settings.cohort AND (p.mode IS NULL OR p.mode = 'normal')
),
intros AS (
  SELECT player, ts, sid, foreground_ms
  FROM events WHERE name = 'ftue_step' AND flow = 'onboarding_v3' AND step = 'greet'
  QUALIFY ROW_NUMBER() OVER (PARTITION BY player ORDER BY ts, sid) = 1
),
opening AS (
  SELECT e.*, i.sid AS intro_sid, i.foreground_ms AS intro_ms
  FROM events e JOIN intros i USING (player)
  WHERE e.ts >= i.ts AND e.ts <= i.ts + 86400000000
),
stage_names AS (
  SELECT segment FROM UNNEST(['greet', 'world', 'alert_rain', 'pop', 'points', 'swipe', 'praise', 'high_five',
    'pop_reaction', 'notice_battery', 'notice_offer', 'notice_yes', 'notice_no', 'notice_unavailable', 'handoff', 'wait', 'first_level',
    'first_unlock', 'return', 'first_swipe']) AS segment
),
stage_reach AS (
  SELECT CASE WHEN name = 'first_swipe' THEN name ELSE step END AS segment, COUNT(DISTINCT player) AS n
  FROM opening WHERE name = 'first_swipe' OR (name = 'ftue_step' AND flow = 'onboarding_v3')
  GROUP BY segment
),
first_swipe_clock AS (
  SELECT player, MIN(foreground_ms - intro_ms) / 1000.0 AS seconds
  FROM opening WHERE name = 'first_swipe' AND sid = intro_sid AND foreground_ms >= intro_ms
  GROUP BY player
),
offer AS (
  SELECT player, ts FROM opening WHERE name = 'ftue_step' AND flow = 'onboarding_v3' AND step = 'notice_offer'
  QUALIFY ROW_NUMBER() OVER (PARTITION BY player ORDER BY ts) = 1
),
choices AS (
  SELECT e.player, e.ts, e.result FROM opening e JOIN offer o USING (player)
  WHERE e.name = 'ct_miru_notice_choice' AND e.ts >= o.ts AND e.result IN ('accept', 'skip')
  QUALIFY ROW_NUMBER() OVER (PARTITION BY e.player ORDER BY e.ts) = 1
),
os_results AS (
  SELECT e.player, e.ts, e.result FROM opening e JOIN choices c USING (player)
  WHERE c.result = 'accept' AND e.name = 'ct_miru_reminder' AND e.stage = 'permission' AND e.kind = 'energy'
    AND e.ts BETWEEN c.ts AND c.ts + 90000000
  QUALIFY ROW_NUMBER() OVER (PARTITION BY e.player ORDER BY e.ts) = 1
),
shown_results AS (
  SELECT e.player, CASE e.step WHEN 'notice_yes' THEN 'granted' WHEN 'notice_no' THEN 'denied' ELSE 'unavailable' END AS result
  FROM opening e JOIN choices c USING (player)
  WHERE c.result = 'accept' AND e.name = 'ftue_step' AND e.flow = 'onboarding_v3'
    AND e.step IN ('notice_yes', 'notice_no', 'notice_unavailable') AND e.ts BETWEEN c.ts AND c.ts + 90000000
  QUALIFY ROW_NUMBER() OVER (PARTITION BY e.player ORDER BY e.ts) = 1
),
choice_outcomes AS (
  SELECT c.player, c.ts, CASE WHEN c.result = 'skip' THEN 'skip' ELSE COALESCE(s.result, o.result, 'accept_unresolved') END AS segment
  FROM choices c LEFT JOIN os_results o USING (player) LEFT JOIN shown_results s USING (player)
),
gameplay AS (
  SELECT c.player, c.segment, (MIN(e.ts) - c.ts) / 1000000.0 AS seconds
  FROM choice_outcomes c JOIN opening e USING (player)
  WHERE e.name = 'ftue_step' AND e.flow = 'onboarding_v3' AND e.step = 'wait' AND e.ts >= c.ts
  GROUP BY c.player, c.segment, c.ts
),
visible_steps AS (
  SELECT player, sid, step, ts, foreground_ms
  FROM opening
  WHERE name = 'ftue_step' AND flow = 'onboarding_v3' AND foreground_ms IS NOT NULL
  QUALIFY ROW_NUMBER() OVER (PARTITION BY player, sid, step ORDER BY ts) = 1
),
stage_times AS (
  SELECT player, step, ts, foreground_ms,
    LEAD(foreground_ms) OVER (PARTITION BY player, sid ORDER BY ts, step) AS next_ms
  FROM visible_steps
),
stage_samples AS (
  SELECT player, step, next_ms - foreground_ms AS elapsed_ms
  FROM stage_times WHERE next_ms >= foreground_ms
  QUALIFY ROW_NUMBER() OVER (PARTITION BY player, step ORDER BY ts) = 1
),
stage_durations AS (
  SELECT step, COUNT(*) AS observed,
    (ARRAY_AGG(elapsed_ms / 1000.0 ORDER BY elapsed_ms))
      [SAFE_OFFSET(CAST(CEIL(COUNT(*) * 0.9) AS INT64) - 1)] AS seconds_p90
  FROM stage_samples GROUP BY step
),
permission_segments AS (
  SELECT segment FROM UNNEST(['accept', 'skip', 'granted', 'denied', 'unavailable', 'accept_unresolved']) AS segment
),
permission_counts AS (
  SELECT result AS segment, COUNT(*) AS n FROM choices GROUP BY segment
  UNION ALL SELECT segment, COUNT(*) FROM choice_outcomes WHERE segment != 'skip' GROUP BY segment
),
depletions AS (
  SELECT player, MIN(ts) AS ts FROM events
  WHERE name = 'ct_miru_reminder' AND stage = 'first_depleted' AND kind = 'energy' GROUP BY player
),
help AS (
  SELECT d.player, e.ts, e.install_input_ms
  FROM depletions d JOIN events e USING (player)
  WHERE e.name = 'ct_miru_battery_help' AND e.ts BETWEEN d.ts AND d.ts + 600000000
  QUALIFY ROW_NUMBER() OVER (PARTITION BY d.player ORDER BY e.ts) = 1
),
eligible_help AS (
  SELECT h.* FROM help h CROSS JOIN settings
  WHERE h.ts + 86400000000 <= UNIX_MICROS(TIMESTAMP(scan_to))
),
returns AS (
  SELECT h.player, MIN(e.ts) AS ts
  FROM eligible_help h JOIN events e USING (player)
  WHERE e.name IN ('ct_miru_foreground', 'game_session_start')
    AND e.ts BETWEEN h.ts + 300000000 AND h.ts + 86400000000
  GROUP BY h.player
),
reminders AS (
  SELECT stage, kind, COUNT(*) AS events_count, COUNT(DISTINCT player) AS players
  FROM events WHERE name = 'ct_miru_reminder' AND stage IN ('posted', 'opened') GROUP BY stage, kind
),
funnel AS (
  SELECT 'opening_reach' AS metric, segment, COALESCE(n, 0) AS observed,
    (SELECT COUNT(*) FROM intros) AS eligible, 'share' AS unit
  FROM stage_names LEFT JOIN stage_reach USING (segment)
  UNION ALL SELECT 'permission', segment, COALESCE(n, 0), (SELECT COUNT(*) FROM offer), 'share'
    FROM permission_segments LEFT JOIN permission_counts USING (segment)
  UNION ALL SELECT 'first_battery_help', 'all', (SELECT COUNT(*) FROM help),
    (SELECT COUNT(*) FROM depletions), 'share'
  UNION ALL SELECT 'first_battery_help', 'first_input_600s', (SELECT COUNTIF(install_input_ms < 600000) FROM help),
    (SELECT COUNTIF(install_input_ms IS NOT NULL) FROM help), 'share'
  UNION ALL SELECT 'battery_help_return_24h', 'all', (SELECT COUNT(*) FROM returns),
    (SELECT COUNT(*) FROM eligible_help), 'share'
)
SELECT metric, segment, observed, eligible, SAFE_DIVIDE(observed, eligible) AS value, unit FROM funnel
UNION ALL
SELECT 'first_swipe_foreground_p90', 'same_session', COUNT(*), (SELECT COUNT(*) FROM intros),
  (ARRAY_AGG(seconds ORDER BY seconds))[SAFE_OFFSET(CAST(CEIL(COUNT(*) * 0.9) AS INT64) - 1)], 'seconds'
FROM first_swipe_clock
UNION ALL
SELECT 'opening_step_foreground_p90', d.step, d.observed, r.n, d.seconds_p90, 'seconds'
FROM stage_durations d JOIN stage_reach r ON r.segment = d.step
UNION ALL
SELECT 'choice_to_play_p90', c.segment, COUNT(g.player), COUNT(*),
  (ARRAY_AGG(g.seconds IGNORE NULLS ORDER BY g.seconds))[SAFE_OFFSET(CAST(CEIL(COUNT(g.player) * 0.9) AS INT64) - 1)], 'seconds'
FROM choice_outcomes c LEFT JOIN gameplay g USING (player, segment) GROUP BY c.segment
UNION ALL
SELECT CONCAT('reminder_', stage), kind, events_count, players, NULL, 'events' FROM reminders
ORDER BY metric, segment
