-- Aggregate only, including debug installs to investigate a sideloaded APK's Play purchase.
-- Exports can lag up to the next daily snapshot. The product field is the core ID.
WITH grants AS (
  SELECT (SELECT ANY_VALUE(p.value.string_value) FROM UNNEST(event_params) p WHERE p.key = 'product') AS product,
    (SELECT ANY_VALUE(p.value.string_value) FROM UNNEST(event_params) p WHERE p.key = 'outcome') AS outcome
  FROM `PROJECT_ID.analytics_123456789.events_*`
  WHERE _TABLE_SUFFIX BETWEEN FORMAT_DATE('%Y%m%d', DATE_SUB(CURRENT_DATE('UTC'), INTERVAL 14 DAY))
                          AND FORMAT_DATE('%Y%m%d', CURRENT_DATE('UTC'))
    AND app_info.id = 'io.github.graviton94.donotdisturb' AND platform = 'ANDROID'
    AND event_name = 'purchase_granted'
)
SELECT pass_type AS product, COUNTIF(outcome = 'granted') AS granted, COUNTIF(outcome = 'refused') AS refused
FROM UNNEST(['Turbo', 'Ultra']) AS pass_type
LEFT JOIN grants ON grants.product = pass_type
GROUP BY pass_type
