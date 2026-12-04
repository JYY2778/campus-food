-- 在目标业务库执行。仅调整仍使用原始演示配置的记录，可重复执行。
START TRANSACTION;
UPDATE marketing_campaign
SET end_at = '2027-01-20 23:59:59',
    status = CASE WHEN NOW() <= '2027-01-20 23:59:59' THEN 1 ELSE 2 END
WHERE id = 3 AND merchant_id = 4 AND title = '满30减5' AND campaign_type = 'FULL_REDUCE'
  AND start_at = '2026-11-20 00:00:00' AND end_at = '2026-11-30 23:59:00'
  AND status IN (1, 2);
UPDATE recommend_slot SET end_at = NULL
WHERE slot_code = 'HOME_BANNER' AND status = 1 AND end_at = '2026-11-20 23:59:00'
  AND ((id = 1 AND target_type = 'FOOD' AND target_id = 1 AND title = '今日招牌')
    OR (id = 2 AND target_type = 'MERCHANT' AND target_id = 2 AND title = '轻食新店'));
COMMIT;
