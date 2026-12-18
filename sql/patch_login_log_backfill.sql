-- ============================================================
-- campus-food/sql/patch_login_log_backfill.sql
-- 用 sys_user.last_login_at 回填已有演示用户的登录日志
-- 适用数据库：campus_food
-- 说明：新库可以直接执行；已有库执行后管理端活跃/留存统计才有历史数据。
--       仅当用户没有任何登录日志时补一条，可重复执行。
-- ============================================================

USE campus_food;

INSERT INTO sys_login_log (user_id, login_type, success, message, created_at)
SELECT u.id,
       'PASSWORD',
       1,
       'backfill from sys_user.last_login_at',
       u.last_login_at
FROM sys_user u
WHERE u.last_login_at IS NOT NULL
  AND NOT EXISTS (
      SELECT 1
      FROM sys_login_log l
      WHERE l.user_id = u.id
  );
