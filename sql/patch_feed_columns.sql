-- ============================================================
-- 补齐 user_feed_post 缺失的 privacy / like_count 两列
-- 背景：建表语句.sql 与 UserFeedPostMapper.xml 都要求这两列，
--       但当前 campus_food.user_feed_post 实际只有 6 列，导致
--       发动态/我的动态接口报 Unknown column，seed_all.sql 也无法插入。
-- 说明：本补丁只加列，不删数据；已有行会自动取默认值 privacy=1、like_count=0。
--       脚本可重复执行：列已存在时只输出提示，不会报 1060。
-- ============================================================

USE campus_food;

SET @add_privacy = (
  SELECT IF(COUNT(*) = 0,
    'ALTER TABLE user_feed_post ADD COLUMN privacy TINYINT NOT NULL DEFAULT 1 COMMENT ''隐私:0仅自己可见1公开'' AFTER image_urls',
    'SELECT ''privacy already exists'' AS result')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'user_feed_post'
    AND COLUMN_NAME = 'privacy'
);
PREPARE stmt FROM @add_privacy;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @add_like_count = (
  SELECT IF(COUNT(*) = 0,
    'ALTER TABLE user_feed_post ADD COLUMN like_count INT UNSIGNED NOT NULL DEFAULT 0 COMMENT ''点赞数'' AFTER privacy',
    'SELECT ''like_count already exists'' AS result')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'user_feed_post'
    AND COLUMN_NAME = 'like_count'
);
PREPARE stmt FROM @add_like_count;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
