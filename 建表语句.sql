-- =============================================================================
-- 校园美食智能推荐与社交平台 — MySQL 8 一键初始化脚本
-- 字符集: utf8mb4 / utf8mb4_unicode_ci
--
-- 本文件是项目唯一的 SQL 脚本，已合并：
--   1. 数据库与全部 45 张业务表的结构（含索引、注释、角色初始化）
--   2. 完整演示数据（整库重置，账号密码统一 123456）
--   3. 演示口味/食材标签、首页活动/轮播数据、动态审核字段、登录日志回填
--   4. 原建表/字段补丁：role_id、taste_tags、dislike_ingredients、privacy、
--      like_count、audit_status、user_cart、meal_activity 取消字段等
--
-- 使用方式（MySQL 8）：
--   mysql -uroot -p --default-character-set=utf8mb4 < 建表语句.sql
--   或在 Navicat / DataGrip / MySQL Workbench 中打开本文件后整体执行。
--
-- 警告：脚本会先 DROP 再 CREATE 所有业务表并重新写入演示数据。
--       执行前请先备份现有数据，不要在有真实业务数据的库上直接执行。
--       原分散的建表、补丁与种子 SQL 已全部并入本文件，无需再执行其他脚本。
-- =============================================================================

CREATE DATABASE IF NOT EXISTS campus_food
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

USE campus_food;

SET NAMES utf8mb4;

-- -----------------------------------------------------------------------------
-- 1. 用户 / 角色 / 认证
-- -----------------------------------------------------------------------------

DROP TABLE IF EXISTS sys_user_oauth;
DROP TABLE IF EXISTS sys_user_role;
DROP TABLE IF EXISTS sys_role;
DROP TABLE IF EXISTS sys_login_log;
DROP TABLE IF EXISTS sys_user;

CREATE TABLE sys_user (
  id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '用户ID',
  phone           VARCHAR(20)  DEFAULT NULL COMMENT '手机号',
  email           VARCHAR(128) DEFAULT NULL COMMENT '邮箱',
  password_hash   VARCHAR(100) NOT NULL COMMENT '密码哈希(BCrypt等)',
  nickname        VARCHAR(64)  NOT NULL COMMENT '昵称',
  avatar_url      VARCHAR(512) DEFAULT NULL COMMENT '头像URL',
  gender          TINYINT      NOT NULL DEFAULT 0 COMMENT '性别:0未知1男2女',
  school          VARCHAR(128) DEFAULT NULL COMMENT '所在学校',
  major           VARCHAR(128) DEFAULT NULL COMMENT '专业',
  bio             VARCHAR(512) DEFAULT NULL COMMENT '个人简介',
  privacy_feed    TINYINT      NOT NULL DEFAULT 1 COMMENT '动态是否公开:0否1是',
  privacy_add_friend TINYINT   NOT NULL DEFAULT 1 COMMENT '是否允许陌生人加好友:0否1是',
  status          TINYINT      NOT NULL DEFAULT 1 COMMENT '状态:0禁用1正常',
  role_id         TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '角色ID，对应sys_role.id，默认普通用户(USER)',
  last_login_at   DATETIME     DEFAULT NULL COMMENT '最近登录时间',
  created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '注册时间',
  updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted         TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除:0否1是',
  taste_tags      TEXT         COMMENT '口味标签（如：辣,咸鲜）',
  dislike_ingredients TEXT     COMMENT '不喜欢的食材（如：香菜,折耳根）',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_phone (phone),
  UNIQUE KEY uk_user_email (email),
  KEY idx_user_school (school),
  KEY idx_user_status (status),
  KEY idx_user_created (created_at),
  KEY idx_user_role (role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统用户';

CREATE TABLE sys_role (
  id          TINYINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '角色ID',
  code        VARCHAR(32)  NOT NULL COMMENT '角色编码 USER/MERCHANT/ADMIN',
  name        VARCHAR(64)  NOT NULL COMMENT '角色名称',
  remark      VARCHAR(255) DEFAULT NULL COMMENT '备注',
  created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_role_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='角色';

CREATE TABLE sys_user_role (
  id       BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id  BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  role_id  TINYINT UNSIGNED NOT NULL COMMENT '角色ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_role (user_id, role_id),
  KEY idx_ur_role (role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户角色关联';

CREATE TABLE sys_user_oauth (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id       BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  provider      VARCHAR(32)  NOT NULL COMMENT '提供方:WECHAT/QQ',
  open_id       VARCHAR(128) NOT NULL COMMENT '第三方OpenId',
  union_id      VARCHAR(128) DEFAULT NULL COMMENT 'UnionId',
  extra_json    JSON DEFAULT NULL COMMENT '扩展信息',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '绑定时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_oauth_provider_openid (provider, open_id),
  KEY idx_oauth_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='第三方账号绑定';

CREATE TABLE sys_login_log (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id     BIGINT UNSIGNED DEFAULT NULL COMMENT '用户ID',
  login_type  VARCHAR(32) NOT NULL COMMENT '登录方式:PASSWORD/SMS/OAUTH',
  ip          VARCHAR(64) DEFAULT NULL COMMENT 'IP',
  user_agent  VARCHAR(512) DEFAULT NULL COMMENT 'UA',
  success     TINYINT NOT NULL DEFAULT 1 COMMENT '是否成功',
  message     VARCHAR(255) DEFAULT NULL COMMENT '说明',
  created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '时间',
  PRIMARY KEY (id),
  KEY idx_login_user_time (user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='登录日志';

-- -----------------------------------------------------------------------------
-- 2. 商家 / 店铺
-- -----------------------------------------------------------------------------

DROP TABLE IF EXISTS merchant_qualification;
DROP TABLE IF EXISTS merchant;

CREATE TABLE merchant (
  id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '商家/店铺ID',
  owner_user_id   BIGINT UNSIGNED NOT NULL COMMENT '店主用户ID',
  shop_name       VARCHAR(128) NOT NULL COMMENT '店铺名称',
  campus_area     VARCHAR(64)  DEFAULT NULL COMMENT '校园区域(食堂/商圈)',
  address         VARCHAR(255) NOT NULL COMMENT '地址',
  contact_phone   VARCHAR(20)  NOT NULL COMMENT '联系电话',
  logo_url        VARCHAR(512) DEFAULT NULL COMMENT '店铺Logo',
  description     VARCHAR(1000) DEFAULT NULL COMMENT '店铺简介',
  license_img_url VARCHAR(512) DEFAULT NULL COMMENT '营业执照图片URL',
  audit_status    TINYINT NOT NULL DEFAULT 0 COMMENT '审核:0待审1通过2驳回3取消资格',
  audit_remark    VARCHAR(512) DEFAULT NULL COMMENT '管理员审核备注',
  audited_at      DATETIME DEFAULT NULL COMMENT '审核时间',
  audited_by      BIGINT UNSIGNED DEFAULT NULL COMMENT '审核管理员ID',
  status          TINYINT NOT NULL DEFAULT 0 COMMENT '经营状态:0未开业1营业2停业',
  settled_at      DATETIME DEFAULT NULL COMMENT '入驻通过时间',
  created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '申请时间',
  updated_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted         TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (id),
  KEY idx_merchant_owner (owner_user_id),
  KEY idx_merchant_area (campus_area),
  KEY idx_merchant_audit (audit_status),
  KEY idx_merchant_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='商家店铺';

CREATE TABLE merchant_qualification (
  id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  merchant_id  BIGINT UNSIGNED NOT NULL COMMENT '商家ID',
  doc_type     VARCHAR(64) NOT NULL COMMENT '证件类型',
  doc_url      VARCHAR(512) NOT NULL COMMENT '证件图片URL',
  created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
  PRIMARY KEY (id),
  KEY idx_mq_merchant (merchant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='商家资质附件';

-- -----------------------------------------------------------------------------
-- 3. 美食 / 分类 / 图片
-- -----------------------------------------------------------------------------

DROP TABLE IF EXISTS food_image;
DROP TABLE IF EXISTS food_item;
DROP TABLE IF EXISTS food_category;

CREATE TABLE food_category (
  id          INT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '分类ID',
  parent_id   INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '父分类ID,0为顶级',
  name        VARCHAR(64) NOT NULL COMMENT '分类名(中餐/西餐/小吃等)',
  sort_no     INT NOT NULL DEFAULT 0 COMMENT '排序',
  status      TINYINT NOT NULL DEFAULT 1 COMMENT '1启用0停用',
  created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_fc_parent (parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='美食分类';

CREATE TABLE food_item (
  id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '美食ID',
  merchant_id     BIGINT UNSIGNED NOT NULL COMMENT '商家ID',
  category_id     INT UNSIGNED DEFAULT NULL COMMENT '分类ID',
  name            VARCHAR(128) NOT NULL COMMENT '美食名称',
  food_type       VARCHAR(64) DEFAULT NULL COMMENT '类型标签冗余',
  price           DECIMAL(10,2) NOT NULL COMMENT '价格(元)',
  stock           INT NOT NULL DEFAULT 0 COMMENT '库存',
  description     VARCHAR(2000) DEFAULT NULL COMMENT '描述',
  cover_url       VARCHAR(512) DEFAULT NULL COMMENT '封面图',
  avg_score       DECIMAL(3,2) NOT NULL DEFAULT 0.00 COMMENT '平均评分',
  review_count    INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '评价数',
  sales_count     INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '销量',
  recommend_tag   VARCHAR(128) DEFAULT NULL COMMENT '推荐标签(招牌/新品等)',
  status          TINYINT NOT NULL DEFAULT 0 COMMENT '0草稿1上架2下架',
  created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted         TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  taste_tags      TEXT COMMENT '口味标签（如：辣,咸鲜）',
  ingredients     TEXT COMMENT '食材（如：鸡肉,花生,辣椒）',
  PRIMARY KEY (id),
  KEY idx_food_merchant (merchant_id),
  KEY idx_food_category (category_id),
  KEY idx_food_status_score (status, avg_score),
  KEY idx_food_name (name),
  FULLTEXT KEY ft_food_name_desc (name, description)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='美食商品';

CREATE TABLE food_image (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  food_id     BIGINT UNSIGNED NOT NULL COMMENT '美食ID',
  url         VARCHAR(512) NOT NULL COMMENT '图片URL',
  sort_no     INT NOT NULL DEFAULT 0 COMMENT '排序',
  created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_fi_food (food_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='美食图片';

-- -----------------------------------------------------------------------------
-- 4. 评价 / 点赞 / 回复
-- -----------------------------------------------------------------------------

DROP TABLE IF EXISTS review_reply;
DROP TABLE IF EXISTS review_like;
DROP TABLE IF EXISTS review_image;
DROP TABLE IF EXISTS food_review;

CREATE TABLE food_review (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '评价ID',
  user_id       BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  food_id       BIGINT UNSIGNED NOT NULL COMMENT '美食ID',
  merchant_id   BIGINT UNSIGNED NOT NULL COMMENT '商家ID冗余',
  order_id      BIGINT UNSIGNED DEFAULT NULL COMMENT '关联订单ID',
  score         TINYINT NOT NULL COMMENT '评分1-5',
  content       VARCHAR(2000) DEFAULT NULL COMMENT '文字评价',
  like_count    INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '点赞数',
  audit_status  TINYINT NOT NULL DEFAULT 0 COMMENT '审核:0待审1通过2拒绝',
  status        TINYINT NOT NULL DEFAULT 1 COMMENT '1展示0隐藏',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '评价时间',
  updated_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_review_food (food_id, created_at),
  KEY idx_review_user (user_id),
  KEY idx_review_merchant (merchant_id),
  KEY idx_review_audit (audit_status),
  KEY idx_review_order (order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='美食评价';

CREATE TABLE review_image (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  review_id   BIGINT UNSIGNED NOT NULL COMMENT '评价ID',
  url         VARCHAR(512) NOT NULL COMMENT '图片URL',
  sort_no     INT NOT NULL DEFAULT 0 COMMENT '排序',
  created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_ri_review (review_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='评价图片';

CREATE TABLE review_like (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  review_id   BIGINT UNSIGNED NOT NULL COMMENT '评价ID',
  user_id     BIGINT UNSIGNED NOT NULL COMMENT '点赞用户ID',
  created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '点赞时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_review_like (review_id, user_id),
  KEY idx_rl_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='评价点赞';

CREATE TABLE review_reply (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  review_id     BIGINT UNSIGNED NOT NULL COMMENT '评价ID',
  user_id       BIGINT UNSIGNED NOT NULL COMMENT '回复人用户ID',
  reply_to_uid  BIGINT UNSIGNED DEFAULT NULL COMMENT '被回复用户ID',
  content       VARCHAR(1000) NOT NULL COMMENT '回复内容',
  from_merchant TINYINT NOT NULL DEFAULT 0 COMMENT '是否商家回复:0否1是',
  audit_status  TINYINT NOT NULL DEFAULT 1 COMMENT '审核状态',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '回复时间',
  PRIMARY KEY (id),
  KEY idx_rr_review (review_id),
  KEY idx_rr_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='评价回复';

-- -----------------------------------------------------------------------------
-- 5. 收藏 / 关注 / 提醒
-- -----------------------------------------------------------------------------

DROP TABLE IF EXISTS user_reminder;
DROP TABLE IF EXISTS user_follow_merchant;
DROP TABLE IF EXISTS user_favorite;

CREATE TABLE user_favorite (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id       BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  target_type   TINYINT NOT NULL COMMENT '类型:1美食2店铺',
  target_id     BIGINT UNSIGNED NOT NULL COMMENT '目标ID',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '收藏时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_fav (user_id, target_type, target_id),
  KEY idx_fav_target (target_type, target_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户收藏(美食/店铺)';

CREATE TABLE user_follow_merchant (
  id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id      BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  merchant_id  BIGINT UNSIGNED NOT NULL COMMENT '商家ID',
  created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '关注时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_follow (user_id, merchant_id),
  KEY idx_follow_merchant (merchant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户关注店铺';

CREATE TABLE user_reminder (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id       BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  remind_type   VARCHAR(32) NOT NULL COMMENT '类型:CAMPAIGN/FRIEND_FEED/ORDER等',
  channel       VARCHAR(32) NOT NULL DEFAULT 'INBOX' COMMENT '渠道:INBOX/SMS/PUSH',
  enabled       TINYINT NOT NULL DEFAULT 1 COMMENT '是否开启',
  ref_type      VARCHAR(32) DEFAULT NULL COMMENT '关联类型',
  ref_id        BIGINT UNSIGNED DEFAULT NULL COMMENT '关联ID',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_reminder_user (user_id, remind_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户提醒设置';

-- -----------------------------------------------------------------------------
-- 6. 好友 / 私聊会话元数据 / 群聊
-- 聊天明细建议存 MongoDB；此处保留会话与群组关系及可选消息索引表
-- -----------------------------------------------------------------------------

DROP TABLE IF EXISTS chat_message_index;
DROP TABLE IF EXISTS chat_session_member;
DROP TABLE IF EXISTS chat_group_member;
DROP TABLE IF EXISTS chat_group;
DROP TABLE IF EXISTS chat_session;
DROP TABLE IF EXISTS user_blacklist;
DROP TABLE IF EXISTS friendship;
DROP TABLE IF EXISTS friend_request;

CREATE TABLE friend_request (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '申请ID',
  from_user_id  BIGINT UNSIGNED NOT NULL COMMENT '申请人',
  to_user_id    BIGINT UNSIGNED NOT NULL COMMENT '被申请人',
  message       VARCHAR(255) DEFAULT NULL COMMENT '申请留言',
  status        TINYINT NOT NULL DEFAULT 0 COMMENT '0待处理1同意2拒绝3过期',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '申请时间',
  handled_at    DATETIME DEFAULT NULL COMMENT '处理时间',
  PRIMARY KEY (id),
  KEY idx_fr_to_status (to_user_id, status),
  KEY idx_fr_from (from_user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='好友申请';

CREATE TABLE friendship (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '关系ID',
  user_id       BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  friend_id     BIGINT UNSIGNED NOT NULL COMMENT '好友用户ID',
  remark        VARCHAR(64) DEFAULT NULL COMMENT '备注名',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '成为好友时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_friendship (user_id, friend_id),
  KEY idx_friendship_friend (friend_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='好友关系(双向各一行)';

CREATE TABLE user_blacklist (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id       BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  blocked_uid   BIGINT UNSIGNED NOT NULL COMMENT '被拉黑用户ID',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '拉黑时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_blacklist (user_id, blocked_uid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户黑名单';

CREATE TABLE chat_session (
  id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '会话ID',
  session_type    TINYINT NOT NULL COMMENT '1私聊2群聊',
  peer_user_id    BIGINT UNSIGNED DEFAULT NULL COMMENT '私聊对方用户ID(冗余便于查)',
  group_id        BIGINT UNSIGNED DEFAULT NULL COMMENT '群ID',
  last_msg_preview VARCHAR(255) DEFAULT NULL COMMENT '最后消息摘要',
  last_msg_at     DATETIME DEFAULT NULL COMMENT '最后消息时间',
  created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_cs_group (group_id),
  KEY idx_cs_last (last_msg_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='聊天会话';

CREATE TABLE chat_session_member (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  session_id  BIGINT UNSIGNED NOT NULL COMMENT '会话ID',
  user_id     BIGINT UNSIGNED NOT NULL COMMENT '成员用户ID',
  unread_count INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '未读数',
  joined_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '加入时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_csm (session_id, user_id),
  KEY idx_csm_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='会话成员';

CREATE TABLE chat_group (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '群ID',
  name          VARCHAR(128) NOT NULL COMMENT '群名称',
  owner_user_id BIGINT UNSIGNED NOT NULL COMMENT '群主用户ID',
  avatar_url    VARCHAR(512) DEFAULT NULL COMMENT '群头像',
  notice        VARCHAR(500) DEFAULT NULL COMMENT '群公告',
  max_members   INT NOT NULL DEFAULT 200 COMMENT '人数上限',
  status        TINYINT NOT NULL DEFAULT 1 COMMENT '1正常0解散',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_cg_owner (owner_user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='群聊';

CREATE TABLE chat_group_member (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  group_id    BIGINT UNSIGNED NOT NULL COMMENT '群ID',
  user_id     BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  role        TINYINT NOT NULL DEFAULT 0 COMMENT '0成员1管理员2群主',
  nickname_in_group VARCHAR(64) DEFAULT NULL COMMENT '群内昵称',
  joined_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '入群时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_cgm (group_id, user_id),
  KEY idx_cgm_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='群成员';

CREATE TABLE chat_message_index (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '消息索引ID',
  mongo_msg_id  VARCHAR(64) NOT NULL COMMENT 'Mongo消息ID',
  session_id    BIGINT UNSIGNED NOT NULL COMMENT '会话ID',
  from_user_id  BIGINT UNSIGNED NOT NULL COMMENT '发送者',
  msg_type      VARCHAR(16) NOT NULL COMMENT 'TEXT/IMAGE/EMOJI',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发送时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_mongo_msg (mongo_msg_id),
  KEY idx_cmi_session_time (session_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='聊天消息索引(正文在MongoDB)';

-- -----------------------------------------------------------------------------
-- 7. 拼单约饭
-- -----------------------------------------------------------------------------

DROP TABLE IF EXISTS meal_activity_feedback;
DROP TABLE IF EXISTS meal_activity_member;
DROP TABLE IF EXISTS meal_activity;

CREATE TABLE meal_activity (
  id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '活动ID',
  creator_id      BIGINT UNSIGNED NOT NULL COMMENT '发起者用户ID',
  title           VARCHAR(128) NOT NULL COMMENT '活动名称',
  meet_time       DATETIME NOT NULL COMMENT '活动时间',
  meet_place      VARCHAR(255) NOT NULL COMMENT '地点',
  food_type       VARCHAR(64) DEFAULT NULL COMMENT '美食类型偏好',
  related_food_id BIGINT UNSIGNED DEFAULT NULL COMMENT '关联美食ID',
  related_merchant_id BIGINT UNSIGNED DEFAULT NULL COMMENT '关联店铺ID',
  max_members     INT NOT NULL DEFAULT 10 COMMENT '人数上限',
  current_members INT NOT NULL DEFAULT 1 COMMENT '当前人数(含发起人)',
  description     VARCHAR(1000) DEFAULT NULL COMMENT '说明',
  signup_deadline DATETIME DEFAULT NULL COMMENT '报名截止',
  status          TINYINT NOT NULL DEFAULT 0 COMMENT '0报名中1已满2进行中3结束4取消',
  cancel_reason   VARCHAR(255) DEFAULT NULL COMMENT '取消原因（发起人填写）',
  cancelled_at    DATETIME DEFAULT NULL COMMENT '取消时间',
  created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发布时间',
  updated_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_ma_creator (creator_id),
  KEY idx_ma_time_status (meet_time, status),
  KEY idx_ma_food_type (food_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='拼单约饭活动';

CREATE TABLE meal_activity_member (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  activity_id   BIGINT UNSIGNED NOT NULL COMMENT '活动ID',
  user_id       BIGINT UNSIGNED NOT NULL COMMENT '报名用户ID',
  role          TINYINT NOT NULL DEFAULT 0 COMMENT '0成员1发起人',
  status        TINYINT NOT NULL DEFAULT 1 COMMENT '1已报名2退出3被移除',
  joined_at     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '报名时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_mam (activity_id, user_id),
  KEY idx_mam_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='拼单约饭报名';

CREATE TABLE meal_activity_feedback (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  activity_id   BIGINT UNSIGNED NOT NULL COMMENT '活动ID',
  from_user_id  BIGINT UNSIGNED NOT NULL COMMENT '评价人',
  to_user_id    BIGINT UNSIGNED DEFAULT NULL COMMENT '被评价人(可空表示对活动)',
  score         TINYINT DEFAULT NULL COMMENT '评分1-5',
  content       VARCHAR(500) DEFAULT NULL COMMENT '反馈内容',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '评价时间',
  PRIMARY KEY (id),
  KEY idx_maf_activity (activity_id),
  KEY idx_maf_from (from_user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='拼单约饭结束后反馈';

-- -----------------------------------------------------------------------------
-- 8. 订单 / 支付
-- -----------------------------------------------------------------------------

DROP TABLE IF EXISTS payment_record;
DROP TABLE IF EXISTS order_item;
DROP TABLE IF EXISTS food_order;

CREATE TABLE food_order (
  id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '订单ID',
  order_no        VARCHAR(64) NOT NULL COMMENT '业务订单号',
  user_id         BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  merchant_id     BIGINT UNSIGNED NOT NULL COMMENT '商家ID',
  total_amount    DECIMAL(12,2) NOT NULL COMMENT '订单总金额',
  discount_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '优惠金额',
  pay_amount      DECIMAL(12,2) NOT NULL COMMENT '实付金额',
  campaign_id     BIGINT UNSIGNED DEFAULT NULL COMMENT '使用的活动ID',
  status          VARCHAR(32) NOT NULL COMMENT 'PENDING_PAY/PAID/ACCEPTED/DELIVERING/COMPLETED/CANCELLED',
  delivery_type   TINYINT NOT NULL DEFAULT 1 COMMENT '1自提2配送',
  delivery_address VARCHAR(255) DEFAULT NULL COMMENT '配送地址',
  remark          VARCHAR(255) DEFAULT NULL COMMENT '用户备注',
  paid_at         DATETIME DEFAULT NULL COMMENT '支付时间',
  accepted_at     DATETIME DEFAULT NULL COMMENT '接单时间',
  completed_at    DATETIME DEFAULT NULL COMMENT '完成时间',
  cancelled_at    DATETIME DEFAULT NULL COMMENT '取消时间',
  cancel_reason   VARCHAR(255) DEFAULT NULL COMMENT '取消原因',
  created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '下单时间',
  updated_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_order_no (order_no),
  KEY idx_order_user_time (user_id, created_at),
  KEY idx_order_merchant_status (merchant_id, status),
  KEY idx_order_status_time (status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='订单主表';

CREATE TABLE order_item (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '明细ID',
  order_id      BIGINT UNSIGNED NOT NULL COMMENT '订单ID',
  food_id       BIGINT UNSIGNED NOT NULL COMMENT '美食ID',
  food_name     VARCHAR(128) NOT NULL COMMENT '下单时菜名快照',
  unit_price    DECIMAL(10,2) NOT NULL COMMENT '单价快照',
  quantity      INT NOT NULL DEFAULT 1 COMMENT '数量',
  amount        DECIMAL(12,2) NOT NULL COMMENT '小计',
  PRIMARY KEY (id),
  KEY idx_oi_order (order_id),
  KEY idx_oi_food (food_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='订单明细';

CREATE TABLE payment_record (
  id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '支付记录ID',
  order_id        BIGINT UNSIGNED NOT NULL COMMENT '订单ID',
  order_no        VARCHAR(64) NOT NULL COMMENT '订单号',
  pay_channel     VARCHAR(32) NOT NULL COMMENT '支付渠道:MOCK/WECHAT/ALIPAY',
  trade_no        VARCHAR(128) DEFAULT NULL COMMENT '第三方交易号',
  amount          DECIMAL(12,2) NOT NULL COMMENT '支付金额',
  status          TINYINT NOT NULL DEFAULT 0 COMMENT '0待支付1成功2失败3退款',
  callback_raw    TEXT DEFAULT NULL COMMENT '回调原文',
  paid_at         DATETIME DEFAULT NULL COMMENT '成功时间',
  created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_pay_order (order_id),
  UNIQUE KEY uk_pay_trade (pay_channel, trade_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='支付记录';

-- -----------------------------------------------------------------------------
-- 9. 营销活动
-- -----------------------------------------------------------------------------

DROP TABLE IF EXISTS campaign_food;
DROP TABLE IF EXISTS campaign_stat;
DROP TABLE IF EXISTS marketing_campaign;

CREATE TABLE marketing_campaign (
  id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '活动ID',
  merchant_id     BIGINT UNSIGNED NOT NULL COMMENT '商家ID',
  title           VARCHAR(128) NOT NULL COMMENT '活动标题',
  campaign_type   VARCHAR(32) NOT NULL COMMENT 'DISCOUNT/FULL_REDUCE/GROUP_BUY',
  rule_json       JSON NOT NULL COMMENT '规则JSON(折扣/满减门槛等)',
  start_at        DATETIME NOT NULL COMMENT '开始时间',
  end_at          DATETIME NOT NULL COMMENT '结束时间',
  status          TINYINT NOT NULL DEFAULT 0 COMMENT '0草稿1进行中2结束3下线',
  created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_mc_merchant (merchant_id),
  KEY idx_mc_time (start_at, end_at),
  KEY idx_mc_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='营销活动';

CREATE TABLE campaign_food (
  id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  campaign_id  BIGINT UNSIGNED NOT NULL COMMENT '活动ID',
  food_id      BIGINT UNSIGNED NOT NULL COMMENT '适用美食ID',
  PRIMARY KEY (id),
  UNIQUE KEY uk_cf (campaign_id, food_id),
  KEY idx_cf_food (food_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='活动适用菜品';

CREATE TABLE campaign_stat (
  id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  campaign_id     BIGINT UNSIGNED NOT NULL COMMENT '活动ID',
  participant_cnt INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '参与人数',
  order_cnt       INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '订单数',
  sales_amount    DECIMAL(14,2) NOT NULL DEFAULT 0.00 COMMENT '销售额',
  stat_date       DATE NOT NULL COMMENT '统计日',
  updated_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_cs (campaign_id, stat_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='营销活动效果按日统计';

-- -----------------------------------------------------------------------------
-- 10. 审核 / 公告 / 处罚 / 内容
-- -----------------------------------------------------------------------------

DROP TABLE IF EXISTS platform_notice;
DROP TABLE IF EXISTS recommend_slot;
DROP TABLE IF EXISTS user_punishment;
DROP TABLE IF EXISTS content_audit;

CREATE TABLE content_audit (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '审核单ID',
  content_type  VARCHAR(32) NOT NULL COMMENT 'REVIEW/REPLY/FEED/MERCHANT_INFO/IMAGE',
  content_id    BIGINT UNSIGNED NOT NULL COMMENT '业务内容ID',
  submit_uid    BIGINT UNSIGNED DEFAULT NULL COMMENT '提交用户',
  title         VARCHAR(255) DEFAULT NULL COMMENT '摘要标题',
  snapshot      TEXT DEFAULT NULL COMMENT '内容快照',
  status        TINYINT NOT NULL DEFAULT 0 COMMENT '0待审1通过2拒绝',
  auditor_id    BIGINT UNSIGNED DEFAULT NULL COMMENT '审核人',
  audit_remark  VARCHAR(512) DEFAULT NULL COMMENT '审核意见',
  audited_at    DATETIME DEFAULT NULL COMMENT '审核时间',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
  PRIMARY KEY (id),
  KEY idx_ca_status_time (status, created_at),
  KEY idx_ca_type_content (content_type, content_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='内容/资质审核工单';

CREATE TABLE user_punishment (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id       BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  action        VARCHAR(32) NOT NULL COMMENT 'WARN/LIMIT/BAN',
  reason        VARCHAR(512) NOT NULL COMMENT '原因',
  operator_id   BIGINT UNSIGNED NOT NULL COMMENT '操作管理员',
  expire_at     DATETIME DEFAULT NULL COMMENT '处罚到期(空为永久)',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '处罚时间',
  PRIMARY KEY (id),
  KEY idx_up_user (user_id),
  KEY idx_up_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户处罚记录';

CREATE TABLE platform_notice (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '公告ID',
  title         VARCHAR(128) NOT NULL COMMENT '标题',
  content       TEXT NOT NULL COMMENT '正文',
  publish_status TINYINT NOT NULL DEFAULT 0 COMMENT '0草稿1已发布',
  publisher_id  BIGINT UNSIGNED NOT NULL COMMENT '发布人',
  published_at  DATETIME DEFAULT NULL COMMENT '发布时间',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_pn_status_time (publish_status, published_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='平台公告';

CREATE TABLE recommend_slot (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '推荐位ID',
  slot_code     VARCHAR(64) NOT NULL COMMENT '位置编码(HOME_BANNER等)',
  title         VARCHAR(128) DEFAULT NULL COMMENT '标题',
  target_type   VARCHAR(32) NOT NULL COMMENT 'FOOD/MERCHANT/URL/CAMPAIGN',
  target_id     BIGINT UNSIGNED DEFAULT NULL COMMENT '目标ID',
  link_url      VARCHAR(512) DEFAULT NULL COMMENT '外链',
  image_url     VARCHAR(512) DEFAULT NULL COMMENT '展示图',
  sort_no       INT NOT NULL DEFAULT 0 COMMENT '排序',
  status        TINYINT NOT NULL DEFAULT 1 COMMENT '1启用0停用',
  start_at      DATETIME DEFAULT NULL COMMENT '生效开始',
  end_at        DATETIME DEFAULT NULL COMMENT '生效结束',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_rs_code_status (slot_code, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='首页/活动推荐位';

-- -----------------------------------------------------------------------------
-- 11. 站内消息 / 行为 / 推荐结果 / 统计
-- -----------------------------------------------------------------------------

DROP TABLE IF EXISTS stat_merchant_daily;
DROP TABLE IF EXISTS stat_daily;
DROP TABLE IF EXISTS rec_user_item;
DROP TABLE IF EXISTS user_behavior;
DROP TABLE IF EXISTS inbox_message;

CREATE TABLE inbox_message (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '消息ID',
  user_id       BIGINT UNSIGNED NOT NULL COMMENT '接收用户',
  msg_type      VARCHAR(32) NOT NULL COMMENT 'SYSTEM/CAMPAIGN/FRIEND/ORDER',
  title         VARCHAR(128) NOT NULL COMMENT '标题',
  content       VARCHAR(1000) NOT NULL COMMENT '内容',
  ref_type      VARCHAR(32) DEFAULT NULL COMMENT '关联类型',
  ref_id        BIGINT UNSIGNED DEFAULT NULL COMMENT '关联ID',
  is_read       TINYINT NOT NULL DEFAULT 0 COMMENT '0未读1已读',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发送时间',
  PRIMARY KEY (id),
  KEY idx_inbox_user_read (user_id, is_read, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站内信';

CREATE TABLE user_behavior (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id       BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  behavior_type VARCHAR(32) NOT NULL COMMENT 'VIEW/CLICK/FAV/ORDER/SCORE',
  food_id       BIGINT UNSIGNED DEFAULT NULL COMMENT '美食ID',
  merchant_id   BIGINT UNSIGNED DEFAULT NULL COMMENT '商家ID',
  score         DECIMAL(5,2) DEFAULT NULL COMMENT '隐式/显式权重',
  extra_json    JSON DEFAULT NULL COMMENT '扩展',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发生时间',
  PRIMARY KEY (id),
  KEY idx_ub_user_time (user_id, created_at),
  KEY idx_ub_food_type (food_id, behavior_type),
  KEY idx_ub_type_time (behavior_type, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户行为(供推荐)';

CREATE TABLE rec_user_item (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id       BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  food_id       BIGINT UNSIGNED NOT NULL COMMENT '推荐美食ID',
  score         DECIMAL(10,6) NOT NULL COMMENT '推荐分',
  algo          VARCHAR(32) NOT NULL DEFAULT 'ITEM_CF' COMMENT '算法标识',
  batch_no      VARCHAR(64) NOT NULL COMMENT '批次号',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '生成时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_rec (user_id, food_id, batch_no),
  KEY idx_rec_user_score (user_id, score)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='个性化推荐结果';

CREATE TABLE stat_daily (
  id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  stat_date       DATE NOT NULL COMMENT '统计日',
  user_total      INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '累计用户',
  user_new        INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '新增用户',
  dau             INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '日活',
  order_cnt       INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '订单数',
  gmv             DECIMAL(14,2) NOT NULL DEFAULT 0.00 COMMENT '成交额',
  review_cnt      INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '评价数',
  merchant_active INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '活跃商家数',
  created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '写入时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_stat_daily (stat_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='平台日统计';

CREATE TABLE stat_merchant_daily (
  id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  stat_date       DATE NOT NULL COMMENT '统计日',
  merchant_id     BIGINT UNSIGNED NOT NULL COMMENT '商家ID',
  order_cnt       INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '订单数',
  sales_amount    DECIMAL(14,2) NOT NULL DEFAULT 0.00 COMMENT '销售额',
  avg_score       DECIMAL(3,2) DEFAULT NULL COMMENT '当日均分',
  review_cnt      INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '评价数',
  created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '写入时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_smd (stat_date, merchant_id),
  KEY idx_smd_merchant (merchant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='商家日经营统计';

-- -----------------------------------------------------------------------------
-- 12. 初始化角色
-- -----------------------------------------------------------------------------

INSERT INTO sys_role (id, code, name, remark) VALUES
  (1, 'USER', '普通用户', '默认注册角色'),
  (2, 'MERCHANT', '商家用户', '入驻审核通过后授予'),
  (3, 'ADMIN', '平台管理员', '后台初始化账号')
ON DUPLICATE KEY UPDATE name = VALUES(name);

-- -----------------------------------------------------------------------------
-- 13. 用户美食动态（Feed 正文；时间线 ID 在 Redis）
-- -----------------------------------------------------------------------------

DROP TABLE IF EXISTS user_feed_post;

CREATE TABLE user_feed_post (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '动态ID',
  user_id     BIGINT UNSIGNED NOT NULL COMMENT '发布用户ID',
  content     VARCHAR(2000) NOT NULL COMMENT '动态文字内容',
  food_id     BIGINT UNSIGNED DEFAULT NULL COMMENT '关联美食ID，可空',
  image_urls  VARCHAR(2000) DEFAULT NULL COMMENT '图片URL，多个用英文逗号分隔，可空',
  created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发布时间',
  privacy     TINYINT NOT NULL DEFAULT 1 COMMENT '隐私:0仅自己可见1公开',
  like_count  INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '点赞数',
  audit_status TINYINT NOT NULL DEFAULT 1 COMMENT '审核状态:0待审1通过2不通过',
  PRIMARY KEY (id),
  KEY idx_feed_user_time (user_id, created_at),
  KEY idx_feed_food (food_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户美食动态(Feed)';

-- =============================================================================
-- END
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 10. 购物车
-- -----------------------------------------------------------------------------

DROP TABLE IF EXISTS user_cart;

CREATE TABLE user_cart (
  id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '购物车项ID',
  user_id         BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  food_id         BIGINT UNSIGNED NOT NULL COMMENT '菜品ID',
  quantity        INT NOT NULL DEFAULT 1 COMMENT '数量(1-99)',
  created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_cart_user_food (user_id, food_id),
  KEY idx_cart_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='购物车项（按用户+菜品唯一）';

-- =============================================================================
-- 二、完整演示数据（整库重置）
-- =============================================================================
SET NAMES utf8mb4;

START TRANSACTION;

-- -----------------------------------------------------------------------------
-- 0. 清空业务表（子表 -> 主表；sys_role 不动）
-- -----------------------------------------------------------------------------

DELETE FROM review_reply;
DELETE FROM review_like;
DELETE FROM review_image;
DELETE FROM food_review;

DELETE FROM food_image;
DELETE FROM food_item;
DELETE FROM food_category;

DELETE FROM merchant_qualification;
DELETE FROM merchant;

DELETE FROM user_reminder;
DELETE FROM user_follow_merchant;
DELETE FROM user_favorite;

DELETE FROM chat_message_index;
DELETE FROM chat_session_member;
DELETE FROM chat_group_member;
DELETE FROM chat_group;
DELETE FROM chat_session;
DELETE FROM user_blacklist;
DELETE FROM friendship;
DELETE FROM friend_request;

DELETE FROM meal_activity_feedback;
DELETE FROM meal_activity_member;
DELETE FROM meal_activity;

DELETE FROM payment_record;
DELETE FROM order_item;
DELETE FROM food_order;

DELETE FROM campaign_food;
DELETE FROM campaign_stat;
DELETE FROM marketing_campaign;

DELETE FROM platform_notice;
DELETE FROM recommend_slot;
DELETE FROM user_punishment;
DELETE FROM content_audit;

DELETE FROM stat_merchant_daily;
DELETE FROM stat_daily;
DELETE FROM rec_user_item;
DELETE FROM user_behavior;
DELETE FROM inbox_message;

DELETE FROM user_feed_post;

DELETE FROM sys_user_oauth;
DELETE FROM sys_user_role;
DELETE FROM sys_login_log;
DELETE FROM user_cart;
DELETE FROM sys_user;

-- -----------------------------------------------------------------------------
-- A. 用户与权限
-- 密码统一 123456；BCrypt hash 已用项目同款 BCryptPasswordEncoder 验证
-- 注意：taste_tags / dislike_ingredients 列已包含在上方建表语句中，
--       这里暂不写入，文件末尾的演示标签初始化段会统一写入口味/食材标签。
-- -----------------------------------------------------------------------------

INSERT INTO sys_user (
  id, phone, email, password_hash, nickname, avatar_url, gender, school, major, bio,
  privacy_feed, privacy_add_friend, status, role_id, last_login_at, created_at, updated_at, deleted
) VALUES
(1, '13800000001', 'user1@campus.edu', '$2a$10$Ot2rQsqBnEajdhjbht19YOnB6iYLKcN8.177sx1I1Byv0OcInoq.O', '平台管理员', '/uploads/demo/avatar1.jpg', 0, '某某大学', '软件工程', '平台运营账号', 1, 1, 1, 3, '2026-11-16 08:30:00', '2026-11-01 08:00:00', '2026-11-16 08:30:00', 0),
(2, '13800000002', 'user2@campus.edu', '$2a$10$Ot2rQsqBnEajdhjbht19YOnB6iYLKcN8.177sx1I1Byv0OcInoq.O', '小杨', '/uploads/demo/avatar2.jpg', 1, '某某大学', '软件工程', '爱吃辣，无辣不欢', 1, 1, 1, 1, '2026-11-16 09:10:00', '2026-11-01 09:00:00', '2026-11-16 09:10:00', 0),
(3, '13800000003', 'user3@campus.edu', '$2a$10$Ot2rQsqBnEajdhjbht19YOnB6iYLKcN8.177sx1I1Byv0OcInoq.O', '小李', '/uploads/demo/avatar3.jpg', 2, '某某大学', '软件工程', '轻食主义者', 1, 1, 1, 1, '2026-11-16 09:20:00', '2026-11-01 10:00:00', '2026-11-16 09:20:00', 0),
(4, '13800000004', 'user4@campus.edu', '$2a$10$Ot2rQsqBnEajdhjbht19YOnB6iYLKcN8.177sx1I1Byv0OcInoq.O', '小王', NULL, 1, '某某大学', '软件工程', '夜宵爱好者', 1, 1, 1, 1, '2026-11-15 21:00:00', '2026-11-02 09:00:00', '2026-11-15 21:00:00', 0),
(5, '13800000005', 'user5@campus.edu', '$2a$10$Ot2rQsqBnEajdhjbht19YOnB6iYLKcN8.177sx1I1Byv0OcInoq.O', '小张', '/uploads/demo/avatar5.jpg', 1, '某某大学', '软件工程', '每天都要好好吃饭', 1, 1, 1, 1, '2026-11-15 12:30:00', '2026-11-02 10:00:00', '2026-11-15 12:30:00', 0),
(6, '13800000006', 'user6@campus.edu', '$2a$10$Ot2rQsqBnEajdhjbht19YOnB6iYLKcN8.177sx1I1Byv0OcInoq.O', '小陈', '/uploads/demo/avatar6.jpg', 2, '某某大学', '软件工程', NULL, 1, 1, 1, 1, '2026-11-14 19:00:00', '2026-11-03 09:00:00', '2026-11-14 19:00:00', 0),
(7, '13800000007', 'user7@campus.edu', '$2a$10$Ot2rQsqBnEajdhjbht19YOnB6iYLKcN8.177sx1I1Byv0OcInoq.O', '刘老板', '/uploads/demo/avatar7.jpg', 1, '某某大学', '软件工程', '一食堂家常菜窗口', 1, 1, 1, 2, '2026-11-16 07:30:00', '2026-11-01 11:00:00', '2026-11-16 07:30:00', 0),
(8, '13800000008', 'user8@campus.edu', '$2a$10$Ot2rQsqBnEajdhjbht19YOnB6iYLKcN8.177sx1I1Byv0OcInoq.O', '赵老板', '/uploads/demo/avatar8.jpg', 2, '某某大学', '软件工程', '二食堂轻食沙拉店主', 1, 1, 1, 2, '2026-11-16 08:00:00', '2026-11-02 11:00:00', '2026-11-16 08:00:00', 0),
(9, '13800000009', 'user9@campus.edu', '$2a$10$Ot2rQsqBnEajdhjbht19YOnB6iYLKcN8.177sx1I1Byv0OcInoq.O', '孙老板', '/uploads/demo/avatar9.jpg', 1, '某某大学', '软件工程', '南门深夜烧烤', 1, 1, 1, 2, '2026-11-15 22:00:00', '2026-11-05 11:00:00', '2026-11-15 22:00:00', 0),
(10, '13800000010', 'user10@campus.edu', '$2a$10$Ot2rQsqBnEajdhjbht19YOnB6iYLKcN8.177sx1I1Byv0OcInoq.O', '违规用户', '/uploads/demo/avatar10.jpg', 1, '某某大学', '软件工程', '账号已被封禁', 1, 1, 0, 1, '2026-11-13 20:00:00', '2026-11-06 09:00:00', '2026-11-15 10:00:00', 0);

INSERT INTO sys_user_role (id, user_id, role_id, created_at) VALUES
(1, 1, 3, '2026-11-01 08:00:00'),
(2, 2, 1, '2026-11-01 09:00:00'),
(3, 3, 1, '2026-11-01 10:00:00'),
(4, 4, 1, '2026-11-02 09:00:00'),
(5, 5, 1, '2026-11-02 10:00:00'),
(6, 6, 1, '2026-11-03 09:00:00'),
(7, 7, 2, '2026-11-01 11:00:00'),
(8, 8, 2, '2026-11-02 11:00:00'),
(9, 9, 2, '2026-11-05 11:00:00'),
(10, 10, 1, '2026-11-06 09:00:00');

INSERT INTO sys_user_oauth (id, user_id, provider, open_id, union_id, extra_json, created_at) VALUES
(1, 2, 'WECHAT', 'demo_openid_001', 'demo_union_001', '{"scope":"snsapi_userinfo"}', '2026-11-02 09:30:00');

INSERT INTO sys_login_log (id, user_id, login_type, ip, user_agent, success, message, created_at) VALUES
(1, 1, 'PASSWORD', '127.0.0.1', 'Apifox/1.0', 1, '登录成功', '2026-11-16 08:30:00'),
(2, 2, 'PASSWORD', '127.0.0.1', 'Apifox/1.0', 1, '登录成功', '2026-11-16 09:10:00'),
(3, 3, 'PASSWORD', '127.0.0.1', 'Apifox/1.0', 1, '登录成功', '2026-11-16 09:20:00'),
(4, 2, 'PASSWORD', '127.0.0.1', 'Apifox/1.0', 0, '密码错误', '2026-11-15 20:00:00'),
(5, 10, 'PASSWORD', '127.0.0.1', 'Apifox/1.0', 0, '账号已被封禁', '2026-11-15 10:05:00');

-- -----------------------------------------------------------------------------
-- B. 商家与菜品
-- 店铺 1/2 审核通过且营业；店铺 3 待审未开业，其菜品为下架状态，
-- 公开列表（要求 m.audit_status=1 AND m.status=1）不会展示。
-- -----------------------------------------------------------------------------

INSERT INTO merchant (
  id, owner_user_id, shop_name, campus_area, address, contact_phone, logo_url, description,
  license_img_url, audit_status, audit_remark, audited_at, audited_by, status, settled_at,
  created_at, updated_at, deleted
) VALUES
(1, 7, '一食堂·家常菜', '东区', '东区一食堂一层 1 号窗口', '13800000007', '/uploads/demo/merchant1.jpg', '主打家常盖浇饭和面食，分量足。', '/uploads/demo/license1.jpg', 1, '资质齐全，审核通过', '2026-11-02 10:00:00', 1, 1, '2026-11-02 10:00:00', '2026-11-01 11:10:00', '2026-11-02 10:00:00', 0),
(2, 8, '二食堂·轻食沙拉', '西区', '西区二食堂二层 6 号窗口', '13800000008', '/uploads/demo/merchant2.jpg', '低卡轻食、沙拉和鲜榨饮品。', '/uploads/demo/license2.jpg', 1, '资质齐全，审核通过', '2026-11-03 10:00:00', 1, 1, '2026-11-03 10:00:00', '2026-11-02 11:10:00', '2026-11-03 10:00:00', 0),
(3, 9, '南门·深夜烧烤', '南区', '南门步行街 12 号', '13800000009', '/uploads/demo/merchant3.jpg', '夜间烧烤，正在等待平台审核。', '/uploads/demo/license3.jpg', 0, NULL, NULL, NULL, 0, NULL, '2026-11-05 11:10:00', '2026-11-05 11:10:00', 0);

INSERT INTO merchant_qualification (id, merchant_id, doc_type, doc_url, created_at) VALUES
(1, 1, 'BUSINESS_LICENSE', '/uploads/demo/license1.jpg', '2026-11-01 11:20:00'),
(2, 2, 'BUSINESS_LICENSE', '/uploads/demo/license2.jpg', '2026-11-02 11:20:00'),
(3, 3, 'BUSINESS_LICENSE', '/uploads/demo/license3.jpg', '2026-11-05 11:20:00');

INSERT INTO food_category (id, parent_id, name, sort_no, status, created_at) VALUES
(1, 0, '中餐', 1, 1, '2026-11-01 08:00:00'),
(2, 0, '西餐', 2, 1, '2026-11-01 08:00:00'),
(3, 0, '小吃', 3, 1, '2026-11-01 08:00:00'),
(4, 0, '饮品', 4, 1, '2026-11-01 08:00:00'),
(5, 1, '盖浇饭', 1, 1, '2026-11-01 08:10:00'),
(6, 1, '面食', 2, 1, '2026-11-01 08:10:00');

INSERT INTO food_item (
  id, merchant_id, category_id, name, food_type, price, stock, description, cover_url,
  avg_score, review_count, sales_count, recommend_tag, status, created_at, updated_at, deleted
) VALUES
(1, 1, 5, '番茄炒蛋盖饭', '中餐', 12.00, 100, '家常番茄炒蛋，酸甜下饭。', '/uploads/demo/food1.jpg', 4.50, 2, 88, '招牌', 1, '2026-11-01 12:00:00', '2026-11-16 09:00:00', 0),
(2, 1, 5, '红烧肉盖饭', '中餐', 16.00, 80, '肥瘦相间，配时蔬和卤蛋。', '/uploads/demo/food2.jpg', 4.50, 2, 120, '热门', 1, '2026-11-01 12:10:00', '2026-11-16 09:00:00', 0),
(3, 1, 6, '香辣鸡腿面', '中餐', 14.00, 60, '现煮面条配香辣鸡腿。', '/uploads/demo/food3.jpg', 4.00, 2, 66, '新品', 1, '2026-11-01 12:20:00', '2026-11-16 09:00:00', 0),
(4, 1, 3, '凉拌黄瓜', '小吃', 6.00, 40, '清爽解腻的小菜。', '/uploads/demo/food4.jpg', 4.00, 1, 25, NULL, 2, '2026-11-01 12:30:00', '2026-11-10 09:00:00', 0),
(5, 2, 2, '牛油果鸡胸沙拉', '西餐', 22.00, 50, '低卡高蛋白，配油醋汁。', '/uploads/demo/food5.jpg', 5.00, 1, 42, '招牌', 1, '2026-11-02 12:00:00', '2026-11-16 09:00:00', 0),
(6, 2, 2, '意式肉酱面', '西餐', 20.00, 40, '番茄肉酱，酸甜浓郁。', '/uploads/demo/food6.jpg', 0.00, 0, 37, NULL, 1, '2026-11-02 12:10:00', '2026-11-16 09:00:00', 0),
(7, 2, 4, '鲜榨橙汁', '饮品', 9.00, 100, '当天鲜榨，不加水。', '/uploads/demo/food7.jpg', 5.00, 1, 150, '热销', 1, '2026-11-02 12:20:00', '2026-11-16 09:00:00', 0),
(8, 2, 2, '提拉米苏', '西餐', 15.00, 0, '新品研发中，暂未上架。', '/uploads/demo/food8.jpg', 0.00, 0, 12, NULL, 0, '2026-11-02 12:30:00', '2026-11-10 09:00:00', 0),
(9, 3, 3, '炭烤羊肉串', '小吃', 5.00, 200, '现烤羊肉串，孜然味足。', '/uploads/demo/food9.jpg', 0.00, 0, 0, NULL, 2, '2026-11-05 12:00:00', '2026-11-05 12:00:00', 0),
(10, 3, 3, '烤鸡翅', '小吃', 6.00, 150, '蜜汁烤翅，外焦里嫩。', '/uploads/demo/food10.jpg', 0.00, 0, 0, NULL, 2, '2026-11-05 12:10:00', '2026-11-05 12:10:00', 0),
(11, 3, 3, '烤茄子', '小吃', 8.00, 80, '蒜蓉烤茄子。', '/uploads/demo/food11.jpg', 0.00, 0, 0, NULL, 2, '2026-11-05 12:20:00', '2026-11-05 12:20:00', 0),
(12, 3, 4, '冰镇酸梅汤', '饮品', 6.00, 120, '解腻解辣。', '/uploads/demo/food12.jpg', 0.00, 0, 0, NULL, 2, '2026-11-05 12:30:00', '2026-11-05 12:30:00', 0);

INSERT INTO food_image (id, food_id, url, sort_no, created_at) VALUES
(1, 1, '/uploads/demo/food1_1.jpg', 0, '2026-11-01 12:05:00'),
(2, 2, '/uploads/demo/food2_1.jpg', 0, '2026-11-01 12:15:00'),
(3, 3, '/uploads/demo/food3_1.jpg', 0, '2026-11-01 12:25:00'),
(4, 4, '/uploads/demo/food4_1.jpg', 0, '2026-11-01 12:35:00'),
(5, 5, '/uploads/demo/food5_1.jpg', 0, '2026-11-02 12:05:00'),
(6, 6, '/uploads/demo/food6_1.jpg', 0, '2026-11-02 12:15:00'),
(7, 7, '/uploads/demo/food7_1.jpg', 0, '2026-11-02 12:25:00'),
(8, 8, '/uploads/demo/food8_1.jpg', 0, '2026-11-02 12:35:00'),
(9, 9, '/uploads/demo/food9_1.jpg', 0, '2026-11-05 12:05:00'),
(10, 10, '/uploads/demo/food10_1.jpg', 0, '2026-11-05 12:15:00'),
(11, 11, '/uploads/demo/food11_1.jpg', 0, '2026-11-05 12:25:00'),
(12, 12, '/uploads/demo/food12_1.jpg', 0, '2026-11-05 12:35:00');

-- -----------------------------------------------------------------------------
-- C. 评价互动
-- audit_status：1 通过 / 0 待审 / 2 拒绝；like_count 与 review_like 行数一致
-- -----------------------------------------------------------------------------

INSERT INTO food_review (
  id, user_id, food_id, merchant_id, order_id, score, content, like_count,
  audit_status, status, created_at, updated_at
) VALUES
(1, 2, 1, 1, NULL, 5, '番茄很入味，米饭给得很足。', 2, 1, 1, '2026-11-02 12:10:00', '2026-11-02 12:10:00'),
(2, 3, 1, 1, NULL, 4, '味道不错，就是稍微有点咸。', 1, 1, 1, '2026-11-03 12:20:00', '2026-11-03 12:20:00'),
(3, 4, 2, 1, NULL, 5, '红烧肉软糯，配菜也新鲜。', 2, 1, 1, '2026-11-04 18:30:00', '2026-11-04 18:30:00'),
(4, 5, 2, 1, NULL, 4, '分量很大，性价比高。', 1, 1, 1, '2026-11-05 12:15:00', '2026-11-05 12:15:00'),
(5, 6, 2, 1, NULL, 4, '整体不错，排队有点久。', 0, 0, 1, '2026-11-06 12:40:00', '2026-11-06 12:40:00'),
(6, 2, 3, 1, NULL, 4, '鸡腿很嫩，面条筋道。', 1, 1, 1, '2026-11-07 12:05:00', '2026-11-07 12:05:00'),
(7, 3, 3, 1, NULL, 4, '香辣口味很过瘾。', 0, 1, 1, '2026-11-08 19:00:00', '2026-11-08 19:00:00'),
(8, 4, 4, 1, NULL, 4, '清爽解腻，适合夏天。', 0, 1, 1, '2026-11-09 12:30:00', '2026-11-09 12:30:00'),
(9, 5, 5, 2, NULL, 5, '鸡胸肉不柴，酱汁好吃。', 1, 1, 1, '2026-11-09 18:20:00', '2026-11-09 18:20:00'),
(10, 6, 6, 2, NULL, 4, '肉酱给得很足。', 0, 2, 1, '2026-11-10 12:10:00', '2026-11-10 12:10:00'),
(11, 2, 7, 2, NULL, 5, '真的是鲜榨的，很甜。', 0, 1, 1, '2026-11-12 15:00:00', '2026-11-12 15:00:00'),
(12, 3, 8, 2, NULL, 3, '甜度有点高。', 0, 0, 1, '2026-11-13 16:00:00', '2026-11-13 16:00:00');

INSERT INTO review_image (id, review_id, url, sort_no, created_at) VALUES
(1, 3, '/uploads/demo/review3_1.jpg', 0, '2026-11-04 18:31:00'),
(2, 3, '/uploads/demo/review3_2.jpg', 1, '2026-11-04 18:31:00'),
(3, 6, '/uploads/demo/review6_1.jpg', 0, '2026-11-07 12:06:00'),
(4, 6, '/uploads/demo/review6_2.jpg', 1, '2026-11-07 12:06:00'),
(5, 9, '/uploads/demo/review9_1.jpg', 0, '2026-11-09 18:21:00'),
(6, 9, '/uploads/demo/review9_2.jpg', 1, '2026-11-09 18:21:00');

INSERT INTO review_like (id, review_id, user_id, created_at) VALUES
(1, 1, 3, '2026-11-02 13:00:00'),
(2, 1, 4, '2026-11-02 14:00:00'),
(3, 2, 2, '2026-11-03 13:10:00'),
(4, 3, 5, '2026-11-04 19:00:00'),
(5, 3, 6, '2026-11-04 19:05:00'),
(6, 4, 2, '2026-11-05 13:00:00'),
(7, 6, 6, '2026-11-07 13:00:00'),
(8, 9, 2, '2026-11-09 19:00:00');

INSERT INTO review_reply (
  id, review_id, user_id, reply_to_uid, content, from_merchant, audit_status, created_at
) VALUES
(1, 1, 3, 2, '我也觉得这家番茄炒蛋好吃。', 0, 1, '2026-11-02 13:20:00'),
(2, 1, 7, 2, '谢谢支持，欢迎常来！', 1, 1, '2026-11-02 14:30:00'),
(3, 3, 5, 4, '下次我也去试试红烧肉。', 0, 1, '2026-11-04 20:00:00'),
(4, 6, 7, 2, '鸡腿每天现卤，欢迎再来。', 1, 1, '2026-11-07 14:00:00'),
(5, 9, 6, 5, '沙拉酱可以再多给一点吗？', 0, 1, '2026-11-09 20:00:00');

INSERT INTO content_audit (
  id, content_type, content_id, submit_uid, title, snapshot, status,
  auditor_id, audit_remark, audited_at, created_at
) VALUES
(1, 'REVIEW', 5, 6, '红烧肉盖饭评价', '整体不错，排队有点久。', 0, NULL, NULL, NULL, '2026-11-06 12:41:00'),
(2, 'REVIEW', 1, 2, '番茄炒蛋盖饭评价', '番茄很入味，米饭给得很足。', 1, 1, '内容正常', '2026-11-02 12:30:00', '2026-11-02 12:11:00'),
(3, 'REVIEW', 10, 6, '意式肉酱面评价', '肉酱给得很足。', 2, 1, '疑似广告内容', '2026-11-10 12:30:00', '2026-11-10 12:11:00');

-- -----------------------------------------------------------------------------
-- D. 收藏与提醒
-- -----------------------------------------------------------------------------

INSERT INTO user_favorite (id, user_id, target_type, target_id, created_at) VALUES
(1, 2, 1, 1, '2026-11-03 12:00:00'),
(2, 2, 1, 3, '2026-11-07 13:00:00'),
(3, 3, 1, 2, '2026-11-04 12:00:00'),
(4, 3, 2, 1, '2026-11-04 12:10:00'),
(5, 4, 1, 5, '2026-11-09 19:00:00'),
(6, 4, 2, 2, '2026-11-09 19:10:00'),
(7, 5, 1, 7, '2026-11-12 16:00:00'),
(8, 6, 2, 3, '2026-11-13 17:00:00');

INSERT INTO user_follow_merchant (id, user_id, merchant_id, created_at) VALUES
(1, 2, 1, '2026-11-03 12:05:00'),
(2, 3, 1, '2026-11-04 12:05:00'),
(3, 4, 2, '2026-11-09 19:05:00'),
(4, 5, 2, '2026-11-12 16:05:00');

INSERT INTO user_reminder (
  id, user_id, remind_type, channel, enabled, ref_type, ref_id, created_at, updated_at
) VALUES
(1, 2, 'CAMPAIGN', 'INBOX', 1, NULL, NULL, '2026-11-01 09:00:00', '2026-11-01 09:00:00'),
(2, 2, 'FRIEND_FEED', 'INBOX', 1, NULL, NULL, '2026-11-01 09:00:00', '2026-11-01 09:00:00'),
(3, 2, 'ORDER', 'INBOX', 1, NULL, NULL, '2026-11-01 09:00:00', '2026-11-01 09:00:00'),
(4, 3, 'CAMPAIGN', 'INBOX', 1, NULL, NULL, '2026-11-01 10:00:00', '2026-11-01 10:00:00'),
(5, 3, 'FRIEND_FEED', 'INBOX', 1, NULL, NULL, '2026-11-01 10:00:00', '2026-11-01 10:00:00'),
(6, 3, 'ORDER', 'INBOX', 1, NULL, NULL, '2026-11-01 10:00:00', '2026-11-01 10:00:00'),
(7, 4, 'CAMPAIGN', 'INBOX', 1, NULL, NULL, '2026-11-02 09:00:00', '2026-11-02 09:00:00'),
(8, 4, 'FRIEND_FEED', 'INBOX', 1, NULL, NULL, '2026-11-02 09:00:00', '2026-11-02 09:00:00'),
(9, 4, 'ORDER', 'INBOX', 1, NULL, NULL, '2026-11-02 09:00:00', '2026-11-02 09:00:00'),
(10, 5, 'CAMPAIGN', 'INBOX', 1, NULL, NULL, '2026-11-02 10:00:00', '2026-11-02 10:00:00'),
(11, 5, 'FRIEND_FEED', 'INBOX', 1, NULL, NULL, '2026-11-02 10:00:00', '2026-11-02 10:00:00'),
(12, 5, 'ORDER', 'INBOX', 0, NULL, NULL, '2026-11-02 10:00:00', '2026-11-10 09:00:00'),
(13, 6, 'CAMPAIGN', 'INBOX', 0, NULL, NULL, '2026-11-03 09:00:00', '2026-11-11 09:00:00'),
(14, 6, 'FRIEND_FEED', 'INBOX', 1, NULL, NULL, '2026-11-03 09:00:00', '2026-11-03 09:00:00'),
(15, 6, 'ORDER', 'INBOX', 1, NULL, NULL, '2026-11-03 09:00:00', '2026-11-03 09:00:00');

-- -----------------------------------------------------------------------------
-- E. 社交：好友 / 黑名单 / 会话 / 群聊
-- 好友关系双向各一行；用户 2 拉黑用户 4
-- -----------------------------------------------------------------------------

INSERT INTO friend_request (id, from_user_id, to_user_id, message, status, created_at, handled_at) VALUES
(1, 2, 6, '周末一起探店吗？', 0, '2026-11-15 10:00:00', NULL),
(2, 5, 2, '一起吃饭吧', 1, '2026-11-07 09:00:00', '2026-11-07 10:00:00'),
(3, 4, 2, '加个好友', 2, '2026-11-08 09:00:00', '2026-11-08 12:00:00');

INSERT INTO friendship (id, user_id, friend_id, remark, created_at) VALUES
(1, 2, 3, '小李', '2026-11-08 10:00:00'),
(2, 3, 2, '小杨', '2026-11-08 10:00:00'),
(3, 2, 5, '小张', '2026-11-08 11:00:00'),
(4, 5, 2, '小杨', '2026-11-08 11:00:00'),
(5, 3, 6, '小陈', '2026-11-09 09:00:00'),
(6, 6, 3, '小李', '2026-11-09 09:00:00');

INSERT INTO user_blacklist (id, user_id, blocked_uid, created_at) VALUES
(1, 2, 4, '2026-11-08 13:00:00');

INSERT INTO chat_session (
  id, session_type, peer_user_id, group_id, last_msg_preview, last_msg_at, created_at, updated_at
) VALUES
(1, 1, 3, NULL, '明天中午一起吃饭吗？', '2026-11-14 10:03:00', '2026-11-13 09:00:00', '2026-11-14 10:03:00'),
(2, 1, 5, NULL, '好的，老地方见。', '2026-11-15 11:32:00', '2026-11-15 11:30:00', '2026-11-15 11:32:00');

INSERT INTO chat_session_member (id, session_id, user_id, unread_count, joined_at) VALUES
(1, 1, 2, 0, '2026-11-13 09:00:00'),
(2, 1, 3, 2, '2026-11-13 09:00:00'),
(3, 2, 2, 2, '2026-11-15 11:30:00'),
(4, 2, 5, 0, '2026-11-15 11:30:00');

INSERT INTO chat_message_index (id, mongo_msg_id, session_id, from_user_id, msg_type, created_at) VALUES
(1, 'demo_msg_0001', 1, 2, 'TEXT', '2026-11-14 10:00:00'),
(2, 'demo_msg_0002', 1, 3, 'TEXT', '2026-11-14 10:02:00'),
(3, 'demo_msg_0003', 1, 2, 'IMAGE', '2026-11-14 10:03:00'),
(4, 'demo_msg_0004', 2, 2, 'TEXT', '2026-11-15 11:30:00'),
(5, 'demo_msg_0005', 2, 5, 'TEXT', '2026-11-15 11:31:00'),
(6, 'demo_msg_0006', 2, 5, 'IMAGE', '2026-11-15 11:32:00');

INSERT INTO chat_group (
  id, name, owner_user_id, avatar_url, notice, max_members, status, created_at
) VALUES
(1, '校园美食拼单群', 2, '/uploads/demo/group1.jpg', '文明交流，禁止广告。', 200, 1, '2026-11-05 10:00:00');

INSERT INTO chat_group_member (id, group_id, user_id, role, nickname_in_group, joined_at) VALUES
(1, 1, 2, 2, '群主小杨', '2026-11-05 10:00:00'),
(2, 1, 3, 0, '小李', '2026-11-05 10:10:00'),
(3, 1, 5, 0, '小张', '2026-11-05 10:20:00');

-- -----------------------------------------------------------------------------
-- F. 拼单约饭
-- current_members 与 meal_activity_member 中 status=1 的行数一致
-- 活动 1/2 改到 11-18，避免演示时已经过期
-- -----------------------------------------------------------------------------

INSERT INTO meal_activity (
  id, creator_id, title, meet_time, meet_place, food_type, related_food_id, related_merchant_id,
  max_members, current_members, description, signup_deadline, status, created_at, updated_at
) VALUES
(1, 2, '周三中午一食堂拼单', '2026-11-18 12:00:00', '东区一食堂门口', '中餐', 1, 1, 6, 3, '一起吃番茄炒蛋盖饭，AA。', '2026-11-18 11:30:00', 0, '2026-11-14 09:00:00', '2026-11-15 09:00:00'),
(2, 3, '周三晚轻食局', '2026-11-18 18:30:00', '西区二食堂二层', '西餐', 5, 2, 3, 3, '轻食沙拉，名额已满。', '2026-11-18 17:00:00', 1, '2026-11-13 10:00:00', '2026-11-15 10:00:00'),
(3, 4, '上周五烧烤局', '2026-11-13 19:00:00', '南门步行街', '小吃', 9, 3, 5, 2, '已经结束的烧烤拼单。', '2026-11-13 17:00:00', 3, '2026-11-10 09:00:00', '2026-11-13 21:00:00');

INSERT INTO meal_activity_member (id, activity_id, user_id, role, status, joined_at) VALUES
(1, 1, 2, 1, 1, '2026-11-14 09:00:00'),
(2, 1, 3, 0, 1, '2026-11-14 10:00:00'),
(3, 1, 6, 0, 1, '2026-11-15 09:00:00'),
(4, 2, 3, 1, 1, '2026-11-13 10:00:00'),
(5, 2, 2, 0, 1, '2026-11-13 11:00:00'),
(6, 2, 4, 0, 1, '2026-11-15 10:00:00'),
(7, 3, 4, 1, 1, '2026-11-10 09:00:00'),
(8, 3, 2, 0, 1, '2026-11-10 10:00:00');

INSERT INTO meal_activity_feedback (id, activity_id, from_user_id, to_user_id, score, content, created_at) VALUES
(1, 3, 2, 4, 5, '组织得不错，烧烤很好吃。', '2026-11-13 21:30:00'),
(2, 3, 4, 2, 4, '下次还来，就是有点远。', '2026-11-13 21:40:00');

-- -----------------------------------------------------------------------------
-- G. 订单与支付
-- total_amount = order_item.amount 合计；pay_amount = total_amount - discount_amount
-- -----------------------------------------------------------------------------

INSERT INTO food_order (
  id, order_no, user_id, merchant_id, total_amount, discount_amount, pay_amount, campaign_id,
  status, delivery_type, delivery_address, remark, paid_at, accepted_at, completed_at,
  cancelled_at, cancel_reason, created_at, updated_at
) VALUES
(1, '2026111400001', 2, 1, 24.00, 4.00, 20.00, 1, 'PAID', 1, NULL, '不要香菜', '2026-11-14 12:05:00', NULL, NULL, NULL, NULL, '2026-11-14 12:00:00', '2026-11-14 12:05:00'),
(2, '2026111500001', 3, 2, 31.00, 0.00, 31.00, NULL, 'ACCEPTED', 1, NULL, NULL, '2026-11-15 11:32:00', '2026-11-15 11:35:00', NULL, NULL, NULL, '2026-11-15 11:30:00', '2026-11-15 11:35:00'),
(3, '2026111000001', 4, 1, 30.00, 0.00, 30.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-11-10 18:02:00', '2026-11-10 18:05:00', '2026-11-10 18:40:00', NULL, NULL, '2026-11-10 18:00:00', '2026-11-10 18:40:00'),
(4, '2026111200001', 5, 2, 20.00, 0.00, 20.00, NULL, 'CANCELLED', 1, NULL, NULL, NULL, NULL, NULL, '2026-11-12 12:10:00', '临时有事', '2026-11-12 12:00:00', '2026-11-12 12:10:00');

INSERT INTO order_item (id, order_id, food_id, food_name, unit_price, quantity, amount) VALUES
(1, 1, 1, '番茄炒蛋盖饭', 12.00, 2, 24.00),
(2, 2, 5, '牛油果鸡胸沙拉', 22.00, 1, 22.00),
(3, 2, 7, '鲜榨橙汁', 9.00, 1, 9.00),
(4, 3, 2, '红烧肉盖饭', 16.00, 1, 16.00),
(5, 3, 3, '香辣鸡腿面', 14.00, 1, 14.00),
(6, 4, 6, '意式肉酱面', 20.00, 1, 20.00);

INSERT INTO payment_record (
  id, order_id, order_no, pay_channel, trade_no, amount, status, callback_raw, paid_at, created_at
) VALUES
(1, 1, '2026111400001', 'MOCK', 'MOCK202611140001', 20.00, 1, '{"result":"SUCCESS"}', '2026-11-14 12:05:00', '2026-11-14 12:04:00'),
(2, 2, '2026111500001', 'MOCK', 'MOCK202611150001', 31.00, 1, '{"result":"SUCCESS"}', '2026-11-15 11:32:00', '2026-11-15 11:31:00'),
(3, 3, '2026111000001', 'MOCK', 'MOCK202611100001', 30.00, 1, '{"result":"SUCCESS"}', '2026-11-10 18:02:00', '2026-11-10 18:01:00');

-- -----------------------------------------------------------------------------
-- H. 营销活动
-- 活动 2 已结束且没有订单使用，统计改为 0，避免与订单对不上
-- -----------------------------------------------------------------------------

INSERT INTO marketing_campaign (
  id, merchant_id, title, campaign_type, rule_json, start_at, end_at, status, created_at, updated_at
) VALUES
(1, 1, '满20减4', 'FULL_REDUCE', '{"threshold":20,"reduce":4}', '2026-11-10 00:00:00', '2026-11-20 23:59:00', 1, '2026-11-09 10:00:00', '2026-11-09 10:00:00'),
(2, 2, '全场9折', 'DISCOUNT', '{"discount":0.9}', '2026-11-01 00:00:00', '2026-11-12 23:59:00', 2, '2026-11-01 09:00:00', '2026-11-13 00:00:00');

INSERT INTO campaign_food (id, campaign_id, food_id) VALUES
(1, 1, 1),
(2, 1, 2),
(3, 2, 5),
(4, 2, 7);

INSERT INTO campaign_stat (
  id, campaign_id, participant_cnt, order_cnt, sales_amount, stat_date, updated_at
) VALUES
(1, 1, 2, 1, 20.00, '2026-11-14', '2026-11-14 23:59:00'),
(2, 2, 0, 0, 0.00, '2026-11-11', '2026-11-11 23:59:00');

-- -----------------------------------------------------------------------------
-- I. 审核 / 公告 / 处罚 / 推荐位
-- -----------------------------------------------------------------------------

INSERT INTO user_punishment (
  id, user_id, action, reason, operator_id, expire_at, created_at
) VALUES
(1, 10, 'BAN', '多次发布违规广告内容', 1, NULL, '2026-11-15 10:00:00');

INSERT INTO platform_notice (
  id, title, content, publish_status, publisher_id, published_at, created_at, updated_at
) VALUES
(1, '平台上线公告', '校园美食平台正式上线，欢迎同学们使用。', 1, 1, '2026-11-01 09:00:00', '2026-11-01 08:30:00', '2026-11-01 09:00:00'),
(2, '双十一食堂优惠活动', '11 月 10 日至 16 日，多家店铺满减活动进行中。', 1, 1, '2026-11-08 10:00:00', '2026-11-08 09:30:00', '2026-11-08 10:00:00'),
(3, '期末推荐算法调整说明', '草稿：期末期间推荐权重调整方案。', 0, 1, NULL, '2026-11-15 15:00:00', '2026-11-15 15:00:00');

INSERT INTO recommend_slot (
  id, slot_code, title, target_type, target_id, link_url, image_url, sort_no, status,
  start_at, end_at, created_at
) VALUES
(1, 'HOME_BANNER', '今日招牌', 'FOOD', 1, NULL, '/uploads/demo/banner1.jpg', 1, 1, '2026-11-01 00:00:00', NULL, '2026-11-01 08:00:00'),
(2, 'HOME_BANNER', '轻食新店', 'MERCHANT', 2, NULL, '/uploads/demo/banner2.jpg', 2, 1, '2026-11-01 00:00:00', NULL, '2026-11-02 08:00:00'),
(3, 'HOME_BANNER', '更多活动', 'URL', NULL, 'https://example.com/campus-food', '/uploads/demo/banner3.jpg', 3, 1, '2026-11-01 00:00:00', '2026-11-20 23:59:00', '2026-11-03 08:00:00');

-- -----------------------------------------------------------------------------
-- J. 站内消息 / 用户行为 / 统计
-- -----------------------------------------------------------------------------

INSERT INTO inbox_message (
  id, user_id, msg_type, title, content, ref_type, ref_id, is_read, created_at
) VALUES
(1, 2, 'SYSTEM', '欢迎使用校园美食平台', '完善资料后可以获得更准确的推荐。', NULL, NULL, 1, '2026-11-01 09:10:00'),
(2, 2, 'ORDER', '订单已支付', '订单 2026111400001 已支付成功。', 'ORDER', 1, 1, '2026-11-14 12:05:00'),
(3, 3, 'CAMPAIGN', '满20减4活动进行中', '一食堂·家常菜满 20 减 4。', 'CAMPAIGN', 1, 0, '2026-11-10 09:00:00'),
(4, 4, 'ORDER', '订单已完成', '订单 2026111000001 已完成，欢迎评价。', 'ORDER', 3, 0, '2026-11-10 18:40:00');

INSERT INTO user_behavior (
  id, user_id, behavior_type, food_id, merchant_id, score, extra_json, created_at
) VALUES
(1, 2, 'VIEW', 1, 1, 1.00, '{"source":"demo"}', '2026-11-10 12:00:00'),
(2, 2, 'FAV', 1, 1, 2.00, '{"source":"demo"}', '2026-11-10 12:05:00'),
(3, 2, 'ORDER', 1, 1, 3.00, '{"source":"demo"}', '2026-11-14 12:00:00'),
(4, 2, 'SCORE', 1, 1, 5.00, '{"source":"demo"}', '2026-11-14 12:10:00'),
(5, 3, 'VIEW', 2, 1, 1.00, '{"source":"demo"}', '2026-11-11 12:00:00'),
(6, 3, 'FAV', 3, 1, 2.00, '{"source":"demo"}', '2026-11-11 12:05:00'),
(7, 3, 'ORDER', 2, 1, 3.00, '{"source":"demo"}', '2026-11-15 11:30:00'),
(8, 3, 'SCORE', 2, 1, 4.00, '{"source":"demo"}', '2026-11-15 11:40:00'),
(9, 4, 'VIEW', 5, 2, 1.00, '{"source":"demo"}', '2026-11-12 12:00:00'),
(10, 4, 'FAV', 5, 2, 2.00, '{"source":"demo"}', '2026-11-12 12:05:00'),
(11, 4, 'ORDER', 3, 1, 3.00, '{"source":"demo"}', '2026-11-10 18:00:00'),
(12, 4, 'SCORE', 3, 1, 4.00, '{"source":"demo"}', '2026-11-10 18:50:00'),
(13, 5, 'VIEW', 7, 2, 1.00, '{"source":"demo"}', '2026-11-13 12:00:00'),
(14, 5, 'FAV', 7, 2, 2.00, '{"source":"demo"}', '2026-11-13 12:05:00'),
(15, 5, 'ORDER', 5, 2, 3.00, '{"source":"demo"}', '2026-11-16 11:30:00'),
(16, 5, 'SCORE', 5, 2, 5.00, '{"source":"demo"}', '2026-11-16 11:40:00'),
(17, 6, 'VIEW', 2, 1, 1.00, '{"source":"demo"}', '2026-11-14 12:00:00'),
(18, 6, 'FAV', 1, 1, 2.00, '{"source":"demo"}', '2026-11-14 12:05:00'),
(19, 6, 'ORDER', 6, 2, 3.00, '{"source":"demo"}', '2026-11-14 19:00:00'),
(20, 6, 'SCORE', 6, 2, 4.00, '{"source":"demo"}', '2026-11-14 19:10:00');

INSERT INTO stat_daily (
  id, stat_date, user_total, user_new, dau, order_cnt, gmv, review_cnt, merchant_active, created_at
) VALUES
(1, '2026-11-10', 10, 0, 5, 1, 30.00, 1, 2, '2026-11-10 23:59:00'),
(2, '2026-11-11', 10, 0, 6, 0, 0.00, 0, 2, '2026-11-11 23:59:00'),
(3, '2026-11-12', 10, 0, 5, 1, 0.00, 1, 2, '2026-11-12 23:59:00'),
(4, '2026-11-13', 10, 0, 7, 0, 0.00, 1, 2, '2026-11-13 23:59:00'),
(5, '2026-11-14', 10, 0, 6, 1, 20.00, 0, 2, '2026-11-14 23:59:00'),
(6, '2026-11-15', 10, 0, 8, 1, 31.00, 0, 2, '2026-11-15 23:59:00'),
(7, '2026-11-16', 10, 0, 7, 0, 0.00, 0, 2, '2026-11-16 23:59:00');

INSERT INTO stat_merchant_daily (
  id, stat_date, merchant_id, order_cnt, sales_amount, avg_score, review_cnt, created_at
) VALUES
(1, '2026-11-10', 1, 1, 30.00, 4.00, 1, '2026-11-10 23:59:00'),
(2, '2026-11-10', 2, 0, 0.00, 5.00, 0, '2026-11-10 23:59:00'),
(3, '2026-11-10', 3, 0, 0.00, NULL, 0, '2026-11-10 23:59:00'),
(4, '2026-11-11', 1, 0, 0.00, 4.00, 1, '2026-11-11 23:59:00'),
(5, '2026-11-11', 2, 0, 0.00, 5.00, 0, '2026-11-11 23:59:00'),
(6, '2026-11-11', 3, 0, 0.00, NULL, 0, '2026-11-11 23:59:00'),
(7, '2026-11-12', 1, 0, 0.00, 4.00, 0, '2026-11-12 23:59:00'),
(8, '2026-11-12', 2, 0, 0.00, 5.00, 0, '2026-11-12 23:59:00'),
(9, '2026-11-12', 3, 0, 0.00, NULL, 0, '2026-11-12 23:59:00'),
(10, '2026-11-13', 1, 0, 0.00, 4.00, 0, '2026-11-13 23:59:00'),
(11, '2026-11-13', 2, 0, 0.00, 5.00, 0, '2026-11-13 23:59:00'),
(12, '2026-11-13', 3, 0, 0.00, NULL, 0, '2026-11-13 23:59:00'),
(13, '2026-11-14', 1, 1, 20.00, 4.50, 1, '2026-11-14 23:59:00'),
(14, '2026-11-14', 2, 0, 0.00, 5.00, 0, '2026-11-14 23:59:00'),
(15, '2026-11-14', 3, 0, 0.00, NULL, 0, '2026-11-14 23:59:00'),
(16, '2026-11-15', 1, 0, 0.00, 4.50, 0, '2026-11-15 23:59:00'),
(17, '2026-11-15', 2, 1, 31.00, 5.00, 0, '2026-11-15 23:59:00'),
(18, '2026-11-15', 3, 0, 0.00, NULL, 0, '2026-11-15 23:59:00'),
(19, '2026-11-16', 1, 0, 0.00, 4.50, 0, '2026-11-16 23:59:00'),
(20, '2026-11-16', 2, 0, 0.00, 5.00, 0, '2026-11-16 23:59:00'),
(21, '2026-11-16', 3, 0, 0.00, NULL, 0, '2026-11-16 23:59:00');

-- -----------------------------------------------------------------------------
-- K. 用户动态
-- -----------------------------------------------------------------------------

INSERT INTO user_feed_post (
  id, user_id, content, food_id, image_urls, created_at, privacy, like_count
) VALUES
(1, 2, '今天的一食堂番茄炒蛋盖饭，绝了。', 1, '/uploads/demo/feed1.jpg,/uploads/demo/feed2.jpg', '2026-11-14 12:30:00', 1, 3),
(2, 3, '轻食沙拉打卡，继续保持。', 5, NULL, '2026-11-15 12:00:00', 1, 1),
(3, 4, '深夜烧烤走起。', 9, NULL, '2026-11-15 21:30:00', 1, 0),
(4, 5, '一个人也要好好吃饭。', 6, NULL, '2026-11-13 12:30:00', 0, 0),
(5, 6, '分享一家宝藏小店。', NULL, '/uploads/demo/feed3.jpg', '2026-11-12 18:00:00', 1, 2);

-- -----------------------------------------------------------------------------
-- L. 扩展演示数据（第二期）
-- 新增 6 个用户（4 商家 + 2 普通用户）、4 家营业店铺、6 个子分类、20 道菜品，
-- 以及配套评价、订单、营销、拼单、动态与统计，区域覆盖本部/南区/北区/东区。
-- -----------------------------------------------------------------------------

INSERT INTO sys_user (
  id, phone, email, password_hash, nickname, avatar_url, gender, school, major, bio,
  privacy_feed, privacy_add_friend, status, role_id, last_login_at, created_at, updated_at, deleted
) VALUES
(11, '13800000011', 'user11@campus.edu', '$2a$10$Ot2rQsqBnEajdhjbht19YOnB6iYLKcN8.177sx1I1Byv0OcInoq.O', '陈老板', '/uploads/demo/avatar11.jpg', 1, '某某大学', '软件工程', '北区川味小炒店主', 1, 1, 1, 2, '2026-11-23 08:10:00', '2026-11-17 09:00:00', '2026-11-23 08:10:00', 0),
(12, '13800000012', 'user12@campus.edu', '$2a$10$Ot2rQsqBnEajdhjbht19YOnB6iYLKcN8.177sx1I1Byv0OcInoq.O', '林老板', '/uploads/demo/avatar12.jpg', 2, '某某大学', '软件工程', '本部咖啡烘焙店主', 1, 1, 1, 2, '2026-11-23 09:20:00', '2026-11-17 09:00:00', '2026-11-23 09:20:00', 0),
(13, '13800000013', 'user13@campus.edu', '$2a$10$Ot2rQsqBnEajdhjbht19YOnB6iYLKcN8.177sx1I1Byv0OcInoq.O', '周老板', '/uploads/demo/avatar13.jpg', 1, '某某大学', '软件工程', '南区粥粉面馆店主', 1, 1, 1, 2, '2026-11-22 07:40:00', '2026-11-17 09:00:00', '2026-11-22 07:40:00', 0),
(14, '13800000014', 'user14@campus.edu', '$2a$10$Ot2rQsqBnEajdhjbht19YOnB6iYLKcN8.177sx1I1Byv0OcInoq.O', '吴老板', '/uploads/demo/avatar14.jpg', 2, '某某大学', '软件工程', '东区甜品站店主', 1, 1, 1, 2, '2026-11-23 10:15:00', '2026-11-17 09:00:00', '2026-11-23 10:15:00', 0),
(15, '13800000015', 'user15@campus.edu', '$2a$10$Ot2rQsqBnEajdhjbht19YOnB6iYLKcN8.177sx1I1Byv0OcInoq.O', '小周', '/uploads/demo/avatar15.jpg', 1, '某某大学', '软件工程', '无辣不欢，爱碳水', 1, 1, 1, 1, '2026-11-24 09:00:00', '2026-11-17 09:00:00', '2026-11-24 09:00:00', 0),
(16, '13800000016', 'user16@campus.edu', '$2a$10$Ot2rQsqBnEajdhjbht19YOnB6iYLKcN8.177sx1I1Byv0OcInoq.O', '小吴', NULL, 2, '某某大学', '软件工程', '咖啡甜品爱好者', 1, 1, 1, 1, '2026-11-24 15:00:00', '2026-11-17 09:00:00', '2026-11-24 15:00:00', 0);

INSERT INTO sys_user_role (id, user_id, role_id, created_at) VALUES
(11, 11, 2, '2026-11-17 09:00:00'),
(12, 12, 2, '2026-11-17 09:00:00'),
(13, 13, 2, '2026-11-17 09:00:00'),
(14, 14, 2, '2026-11-17 09:00:00'),
(15, 15, 1, '2026-11-17 09:00:00'),
(16, 16, 1, '2026-11-17 09:00:00');

INSERT INTO merchant (
  id, owner_user_id, shop_name, campus_area, address, contact_phone, logo_url, description,
  license_img_url, audit_status, audit_remark, audited_at, audited_by, status, settled_at,
  created_at, updated_at, deleted
) VALUES
(4, 11, '北区·川味小炒', '北区', '北区三食堂二层 3 号窗口', '13800000011', '/uploads/demo/merchant4.jpg', '正宗川味，麻辣鲜香，现点现炒。', '/uploads/demo/license4.jpg', 1, '资质齐全，审核通过', '2026-11-18 10:00:00', 1, 1, '2026-11-18 10:00:00', '2026-11-17 10:00:00', '2026-11-18 10:00:00', 0),
(5, 12, '本部·咖啡烘焙', '本部', '本部图书馆一层咖啡角', '13800000012', '/uploads/demo/merchant5.jpg', '手冲咖啡与现烤欧包，自习好去处。', '/uploads/demo/license5.jpg', 1, '资质齐全，审核通过', '2026-11-18 10:10:00', 1, 1, '2026-11-18 10:10:00', '2026-11-17 10:10:00', '2026-11-18 10:10:00', 0),
(6, 13, '南区·粥粉面馆', '南区', '南门商业街 8 号', '13800000013', '/uploads/demo/merchant6.jpg', '广式粥粉面，清淡暖胃。', '/uploads/demo/license6.jpg', 1, '资质齐全，审核通过', '2026-11-18 10:20:00', 1, 1, '2026-11-18 10:20:00', '2026-11-17 10:20:00', '2026-11-18 10:20:00', 0),
(7, 14, '东区·甜品站', '东区', '东区二食堂一层甜品柜', '13800000014', '/uploads/demo/merchant7.jpg', '港式甜品与手打茶饮，现做现卖。', '/uploads/demo/license7.jpg', 1, '资质齐全，审核通过', '2026-11-18 10:30:00', 1, 1, '2026-11-18 10:30:00', '2026-11-17 10:30:00', '2026-11-18 10:30:00', 0);

INSERT INTO merchant_qualification (id, merchant_id, doc_type, doc_url, created_at) VALUES
(4, 4, 'BUSINESS_LICENSE', '/uploads/demo/license4.jpg', '2026-11-17 10:05:00'),
(5, 5, 'BUSINESS_LICENSE', '/uploads/demo/license5.jpg', '2026-11-17 10:15:00'),
(6, 6, 'BUSINESS_LICENSE', '/uploads/demo/license6.jpg', '2026-11-17 10:25:00'),
(7, 7, 'BUSINESS_LICENSE', '/uploads/demo/license7.jpg', '2026-11-17 10:35:00');

INSERT INTO food_category (id, parent_id, name, sort_no, status, created_at) VALUES
(7, 1, '小炒', 3, 1, '2026-11-17 11:00:00'),
(8, 1, '汤粥', 4, 1, '2026-11-17 11:00:00'),
(9, 2, '汉堡披萨', 1, 1, '2026-11-17 11:00:00'),
(10, 4, '咖啡', 1, 1, '2026-11-17 11:00:00'),
(11, 4, '奶茶', 2, 1, '2026-11-17 11:00:00'),
(12, 3, '甜品', 1, 1, '2026-11-17 11:00:00');

INSERT INTO food_item (
  id, merchant_id, category_id, name, food_type, price, stock, description, cover_url,
  avg_score, review_count, sales_count, recommend_tag, status, created_at, updated_at, deleted
) VALUES
(13, 4, 5, '鱼香肉丝盖饭', '中餐', 15.00, 100, '鱼香汁浓郁，配木耳和青笋。', '/uploads/demo/food13.jpg', 4.50, 2, 210, '热门', 1, '2026-11-18 12:00:00', '2026-11-23 09:00:00', 0),
(14, 4, 5, '宫保鸡丁盖饭', '中餐', 15.00, 90, '花生酥脆，鸡丁香辣。', '/uploads/demo/food14.jpg', 5.00, 1, 180, '招牌', 1, '2026-11-18 12:10:00', '2026-11-23 09:00:00', 0),
(15, 4, 5, '麻婆豆腐盖饭', '中餐', 12.00, 70, '麻辣鲜香，豆腐嫩滑。', '/uploads/demo/food15.jpg', 0.00, 0, 140, NULL, 1, '2026-11-18 12:20:00', '2026-11-23 09:00:00', 0),
(16, 4, 7, '水煮牛肉', '中餐', 28.00, 40, '牛肉滑嫩，麻辣过瘾。', '/uploads/demo/food16.jpg', 5.00, 1, 96, '招牌', 1, '2026-11-18 12:30:00', '2026-11-23 09:00:00', 0),
(17, 4, 8, '酸辣汤', '中餐', 6.00, 80, '酸辣开胃，配饭刚好。', '/uploads/demo/food17.jpg', 0.00, 0, 75, NULL, 1, '2026-11-18 12:40:00', '2026-11-23 09:00:00', 0),
(18, 5, 10, '美式咖啡', '饮品', 12.00, 200, '深烘豆现磨，微苦回甘。', '/uploads/demo/food18.jpg', 5.00, 1, 320, '热销', 1, '2026-11-18 13:00:00', '2026-11-23 09:10:00', 0),
(19, 5, 10, '拿铁', '饮品', 15.00, 180, '双份浓缩加鲜奶，口感顺滑。', '/uploads/demo/food19.jpg', 0.00, 0, 280, '招牌', 1, '2026-11-18 13:10:00', '2026-11-23 09:10:00', 0),
(20, 5, 12, '芝士可颂', '甜品', 12.00, 60, '现烤可颂夹芝士，外酥内软。', '/uploads/demo/food20.jpg', 4.00, 1, 90, NULL, 1, '2026-11-18 13:20:00', '2026-11-23 09:10:00', 0),
(21, 5, 12, '提拉米苏杯', '甜品', 16.00, 50, '咖啡酒香与马斯卡彭的经典组合。', '/uploads/demo/food21.jpg', 0.00, 0, 60, '新品', 1, '2026-11-18 13:30:00', '2026-11-23 09:10:00', 0),
(22, 5, 11, '珍珠奶茶', '饮品', 10.00, 150, '红茶奶香，珍珠软糯。', '/uploads/demo/food22.jpg', 0.00, 0, 260, '热销', 1, '2026-11-18 13:40:00', '2026-11-23 09:10:00', 0),
(23, 6, 8, '皮蛋瘦肉粥', '中餐', 9.00, 80, '慢熬米粥配皮蛋瘦肉，暖胃。', '/uploads/demo/food23.jpg', 0.00, 0, 190, '招牌', 1, '2026-11-19 08:00:00', '2026-11-23 09:20:00', 0),
(24, 6, 8, '南瓜小米粥', '中餐', 7.00, 60, '南瓜清甜，小米绵软。', '/uploads/demo/food24.jpg', 0.00, 0, 110, NULL, 1, '2026-11-19 08:10:00', '2026-11-23 09:20:00', 0),
(25, 6, 6, '牛肉粉', '中餐', 15.00, 70, '牛骨汤底，牛肉片给得足。', '/uploads/demo/food25.jpg', 5.00, 1, 230, '热门', 1, '2026-11-19 08:20:00', '2026-11-23 09:20:00', 0),
(26, 6, 6, '酸辣粉', '中餐', 12.00, 80, '红薯粉筋道，酸辣够味。', '/uploads/demo/food26.jpg', 0.00, 0, 160, NULL, 1, '2026-11-19 08:30:00', '2026-11-23 09:20:00', 0),
(27, 6, 6, '葱油拌面', '中餐', 10.00, 90, '葱油喷香，简单耐吃。', '/uploads/demo/food27.jpg', 0.00, 0, 120, NULL, 1, '2026-11-19 08:40:00', '2026-11-23 09:20:00', 0),
(28, 7, 12, '杨枝甘露', '甜品', 14.00, 70, '芒果西柚椰浆，料很足。', '/uploads/demo/food28.jpg', 5.00, 1, 240, '招牌', 1, '2026-11-20 11:00:00', '2026-11-24 09:00:00', 0),
(29, 7, 12, '双皮奶', '甜品', 10.00, 60, '奶香浓郁，口感嫩滑。', '/uploads/demo/food29.jpg', 0.00, 0, 150, '热门', 1, '2026-11-20 11:10:00', '2026-11-24 09:00:00', 0),
(30, 7, 12, '红豆刨冰', '甜品', 9.00, 50, '绵密刨冰配蜜红豆。', '/uploads/demo/food30.jpg', 0.00, 0, 70, NULL, 1, '2026-11-20 11:20:00', '2026-11-24 09:00:00', 0),
(31, 7, 4, '手打柠檬茶', '饮品', 12.00, 120, '鲜柠现打，清爽解腻。', '/uploads/demo/food31.jpg', 0.00, 0, 300, '热销', 1, '2026-11-20 11:30:00', '2026-11-24 09:00:00', 0),
(32, 7, 11, '奥利奥奶昔', '饮品', 13.00, 40, '奥利奥碎加奶昔，甜而不腻。', '/uploads/demo/food32.jpg', 0.00, 0, 45, '新品', 1, '2026-11-20 11:40:00', '2026-11-24 09:00:00', 0);

INSERT INTO food_image (id, food_id, url, sort_no, created_at) VALUES
(13, 13, '/uploads/demo/food13_1.jpg', 0, '2026-11-18 12:05:00'),
(14, 14, '/uploads/demo/food14_1.jpg', 0, '2026-11-18 12:15:00'),
(15, 15, '/uploads/demo/food15_1.jpg', 0, '2026-11-18 12:25:00'),
(16, 16, '/uploads/demo/food16_1.jpg', 0, '2026-11-18 12:35:00'),
(17, 17, '/uploads/demo/food17_1.jpg', 0, '2026-11-18 12:45:00'),
(18, 18, '/uploads/demo/food18_1.jpg', 0, '2026-11-18 13:05:00'),
(19, 19, '/uploads/demo/food19_1.jpg', 0, '2026-11-18 13:15:00'),
(20, 20, '/uploads/demo/food20_1.jpg', 0, '2026-11-18 13:25:00'),
(21, 21, '/uploads/demo/food21_1.jpg', 0, '2026-11-18 13:35:00'),
(22, 22, '/uploads/demo/food22_1.jpg', 0, '2026-11-18 13:45:00'),
(23, 23, '/uploads/demo/food23_1.jpg', 0, '2026-11-19 08:05:00'),
(24, 24, '/uploads/demo/food24_1.jpg', 0, '2026-11-19 08:15:00'),
(25, 25, '/uploads/demo/food25_1.jpg', 0, '2026-11-19 08:25:00'),
(26, 26, '/uploads/demo/food26_1.jpg', 0, '2026-11-19 08:35:00'),
(27, 27, '/uploads/demo/food27_1.jpg', 0, '2026-11-19 08:45:00'),
(28, 28, '/uploads/demo/food28_1.jpg', 0, '2026-11-20 11:05:00'),
(29, 29, '/uploads/demo/food29_1.jpg', 0, '2026-11-20 11:15:00'),
(30, 30, '/uploads/demo/food30_1.jpg', 0, '2026-11-20 11:25:00'),
(31, 31, '/uploads/demo/food31_1.jpg', 0, '2026-11-20 11:35:00'),
(32, 32, '/uploads/demo/food32_1.jpg', 0, '2026-11-20 11:45:00');

INSERT INTO food_review (
  id, user_id, food_id, merchant_id, order_id, score, content, like_count,
  audit_status, status, created_at, updated_at
) VALUES
(13, 2, 13, 4, NULL, 5, '鱼香肉丝酸甜适口，很下饭。', 2, 1, 1, '2026-11-19 12:10:00', '2026-11-19 12:10:00'),
(14, 15, 13, 4, NULL, 4, '份量很足，就是稍微有点油。', 1, 1, 1, '2026-11-19 12:40:00', '2026-11-19 12:40:00'),
(15, 3, 14, 4, NULL, 5, '宫保鸡丁香辣入味。', 2, 1, 1, '2026-11-20 12:20:00', '2026-11-20 12:20:00'),
(16, 16, 16, 4, NULL, 5, '水煮牛肉够辣，配米饭绝了。', 1, 1, 1, '2026-11-21 19:00:00', '2026-11-21 19:00:00'),
(17, 4, 18, 5, NULL, 5, '咖啡香气足，自习必备。', 3, 1, 1, '2026-11-20 09:30:00', '2026-11-20 09:30:00'),
(18, 5, 19, 5, NULL, 4, '拿铁顺口，奶泡细腻。', 0, 0, 1, '2026-11-22 15:10:00', '2026-11-22 15:10:00'),
(19, 6, 20, 5, NULL, 4, '可颂很酥，配咖啡刚好。', 1, 1, 1, '2026-11-22 15:30:00', '2026-11-22 15:30:00'),
(20, 2, 25, 6, NULL, 5, '牛肉给得多，汤头浓郁。', 2, 1, 1, '2026-11-23 12:30:00', '2026-11-23 12:30:00'),
(21, 3, 28, 7, NULL, 5, '杨枝甘露料很足，不腻。', 3, 1, 1, '2026-11-24 20:10:00', '2026-11-24 20:10:00'),
(22, 4, 31, 7, NULL, 4, '柠檬茶清爽解腻。', 0, 0, 1, '2026-11-24 20:30:00', '2026-11-24 20:30:00');

INSERT INTO review_like (id, review_id, user_id, created_at) VALUES
(9, 13, 3, '2026-11-19 13:00:00'),
(10, 13, 4, '2026-11-19 13:10:00'),
(11, 14, 2, '2026-11-19 13:20:00'),
(12, 15, 2, '2026-11-20 13:00:00'),
(13, 15, 5, '2026-11-20 13:10:00'),
(14, 16, 3, '2026-11-21 19:30:00'),
(15, 17, 2, '2026-11-20 10:00:00'),
(16, 17, 3, '2026-11-20 10:10:00'),
(17, 17, 16, '2026-11-20 10:20:00'),
(18, 19, 2, '2026-11-22 16:00:00'),
(19, 20, 3, '2026-11-23 13:00:00'),
(20, 20, 4, '2026-11-23 13:10:00'),
(21, 21, 2, '2026-11-24 20:30:00'),
(22, 21, 3, '2026-11-24 20:40:00'),
(23, 21, 15, '2026-11-24 20:50:00');

INSERT INTO review_reply (
  id, review_id, user_id, reply_to_uid, content, from_merchant, audit_status, created_at
) VALUES
(6, 14, 11, 15, '少放油可以备注，下次给您调整。', 1, 1, '2026-11-19 13:00:00'),
(7, 17, 12, 4, '谢谢支持，欢迎常来自习。', 1, 1, '2026-11-20 10:00:00'),
(8, 20, 5, 2, '这家我也常去，推荐！', 0, 1, '2026-11-23 13:00:00');

INSERT INTO content_audit (
  id, content_type, content_id, submit_uid, title, snapshot, status,
  auditor_id, audit_remark, audited_at, created_at
) VALUES
(4, 'REVIEW', 18, 5, '拿铁评价', '拿铁顺口，奶泡细腻。', 0, NULL, NULL, NULL, '2026-11-22 15:11:00'),
(5, 'REVIEW', 22, 4, '手打柠檬茶评价', '柠檬茶清爽解腻。', 0, NULL, NULL, NULL, '2026-11-24 20:31:00'),
(6, 'REPLY', 6, 11, '商家回复：鱼香肉丝盖饭评价', '少放油可以备注，下次给您调整。', 1, 1, '内容正常', '2026-11-19 13:30:00', '2026-11-19 13:01:00');

INSERT INTO food_order (
  id, order_no, user_id, merchant_id, total_amount, discount_amount, pay_amount, campaign_id,
  status, delivery_type, delivery_address, remark, paid_at, accepted_at, completed_at,
  cancelled_at, cancel_reason, created_at, updated_at
) VALUES
(5, '2026112200001', 15, 4, 30.00, 5.00, 25.00, 3, 'COMPLETED', 1, NULL, '少辣', '2026-11-22 12:05:00', '2026-11-22 12:08:00', '2026-11-22 12:40:00', NULL, NULL, '2026-11-22 12:00:00', '2026-11-22 12:40:00'),
(6, '2026112300001', 16, 5, 27.00, 0.00, 27.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-11-23 15:02:00', '2026-11-23 15:05:00', '2026-11-23 15:25:00', NULL, NULL, '2026-11-23 15:00:00', '2026-11-23 15:25:00'),
(7, '2026112400001', 2, 6, 25.00, 0.00, 25.00, NULL, 'PAID', 1, NULL, NULL, '2026-11-24 12:05:00', NULL, NULL, NULL, NULL, '2026-11-24 12:00:00', '2026-11-24 12:05:00'),
(8, '2026112400002', 3, 7, 26.00, 0.00, 26.00, NULL, 'ACCEPTED', 1, NULL, '少冰', '2026-11-24 19:02:00', '2026-11-24 19:05:00', NULL, NULL, NULL, '2026-11-24 19:00:00', '2026-11-24 19:05:00');

INSERT INTO order_item (id, order_id, food_id, food_name, unit_price, quantity, amount) VALUES
(7, 5, 13, '鱼香肉丝盖饭', 15.00, 1, 15.00),
(8, 5, 14, '宫保鸡丁盖饭', 15.00, 1, 15.00),
(9, 6, 18, '美式咖啡', 12.00, 1, 12.00),
(10, 6, 19, '拿铁', 15.00, 1, 15.00),
(11, 7, 25, '牛肉粉', 15.00, 1, 15.00),
(12, 7, 27, '葱油拌面', 10.00, 1, 10.00),
(13, 8, 28, '杨枝甘露', 14.00, 1, 14.00),
(14, 8, 31, '手打柠檬茶', 12.00, 1, 12.00);

INSERT INTO payment_record (
  id, order_id, order_no, pay_channel, trade_no, amount, status, callback_raw, paid_at, created_at
) VALUES
(4, 5, '2026112200001', 'MOCK', 'MOCK202611220001', 25.00, 1, '{"result":"SUCCESS"}', '2026-11-22 12:05:00', '2026-11-22 12:04:00'),
(5, 6, '2026112300001', 'MOCK', 'MOCK202611230001', 27.00, 1, '{"result":"SUCCESS"}', '2026-11-23 15:02:00', '2026-11-23 15:01:00'),
(6, 7, '2026112400001', 'MOCK', 'MOCK202611240001', 25.00, 1, '{"result":"SUCCESS"}', '2026-11-24 12:05:00', '2026-11-24 12:04:00'),
(7, 8, '2026112400002', 'MOCK', 'MOCK202611240002', 26.00, 1, '{"result":"SUCCESS"}', '2026-11-24 19:02:00', '2026-11-24 19:01:00');

INSERT INTO marketing_campaign (
  id, merchant_id, title, campaign_type, rule_json, start_at, end_at, status, created_at, updated_at
) VALUES
(3, 4, '满30减5', 'FULL_REDUCE', '{"threshold":30,"reduce":5}', '2026-11-20 00:00:00', '2027-01-20 23:59:59', 1, '2026-11-19 10:00:00', '2026-11-19 10:00:00');

INSERT INTO campaign_food (id, campaign_id, food_id) VALUES
(5, 3, 13),
(6, 3, 14);

INSERT INTO campaign_stat (
  id, campaign_id, participant_cnt, order_cnt, sales_amount, stat_date, updated_at
) VALUES
(3, 3, 1, 1, 25.00, '2026-11-22', '2026-11-22 23:59:00');

INSERT INTO meal_activity (
  id, creator_id, title, meet_time, meet_place, food_type, related_food_id, related_merchant_id,
  max_members, current_members, description, signup_deadline, status, created_at, updated_at
) VALUES
(4, 2, '明天中午川味拼单', '2026-11-25 12:00:00', '北区三食堂二层', '中餐', 13, 4, 6, 2, '一起去吃川味小炒，AA。', '2026-11-25 11:30:00', 0, '2026-11-24 09:00:00', '2026-11-24 10:00:00'),
(5, 5, '本部咖啡自习局', '2026-11-25 15:00:00', '本部图书馆咖啡角', '饮品', 18, 5, 4, 2, '咖啡配可颂，边喝边复习。', '2026-11-25 14:30:00', 0, '2026-11-24 10:00:00', '2026-11-24 11:00:00'),
(6, 3, '周四晚甜品局', '2026-11-26 19:00:00', '东区二食堂甜品柜', '小吃', 28, 7, 5, 1, '杨枝甘露和双皮奶都安排上。', '2026-11-26 18:30:00', 0, '2026-11-24 11:00:00', '2026-11-24 12:00:00');

INSERT INTO meal_activity_member (id, activity_id, user_id, role, status, joined_at) VALUES
(9, 4, 2, 1, 1, '2026-11-24 09:00:00'),
(10, 4, 15, 0, 1, '2026-11-24 10:00:00'),
(11, 5, 5, 1, 1, '2026-11-24 10:00:00'),
(12, 5, 16, 0, 1, '2026-11-24 11:00:00'),
(13, 6, 3, 1, 1, '2026-11-24 11:00:00');

INSERT INTO user_feed_post (
  id, user_id, content, food_id, image_urls, created_at, privacy, like_count
) VALUES
(6, 15, '北区新开的川菜窗口，鱼香肉丝盖饭好吃！', 13, '/uploads/demo/feed4.jpg', '2026-11-22 12:30:00', 1, 1),
(7, 16, '咖啡加可颂，期末续命套餐。', 18, '/uploads/demo/feed5.jpg', '2026-11-23 15:30:00', 1, 2),
(8, 2, '东区甜品站打卡，杨枝甘露值得一试。', 28, NULL, '2026-11-24 20:00:00', 1, 1);

INSERT INTO inbox_message (
  id, user_id, msg_type, title, content, ref_type, ref_id, is_read, created_at
) VALUES
(5, 15, 'ORDER', '订单已完成', '订单 2026112200001 已完成，欢迎评价。', 'ORDER', 5, 0, '2026-11-22 12:40:00'),
(6, 3, 'CAMPAIGN', '满30减5活动进行中', '北区·川味小炒满 30 减 5。', 'CAMPAIGN', 3, 0, '2026-11-20 09:00:00'),
(7, 2, 'ORDER', '订单已支付', '订单 2026112400001 已支付成功。', 'ORDER', 7, 1, '2026-11-24 12:05:00');

INSERT INTO user_favorite (id, user_id, target_type, target_id, created_at) VALUES
(9, 15, 1, 13, '2026-11-19 13:00:00'),
(10, 16, 1, 18, '2026-11-20 10:00:00'),
(11, 2, 2, 4, '2026-11-20 12:00:00'),
(12, 3, 1, 28, '2026-11-24 21:00:00');

INSERT INTO user_follow_merchant (id, user_id, merchant_id, created_at) VALUES
(5, 2, 4, '2026-11-20 12:10:00'),
(6, 3, 6, '2026-11-23 13:00:00'),
(7, 5, 5, '2026-11-20 10:05:00'),
(8, 15, 7, '2026-11-24 20:20:00');

INSERT INTO user_behavior (
  id, user_id, behavior_type, food_id, merchant_id, score, extra_json, created_at
) VALUES
(21, 15, 'VIEW', 13, 4, 1.00, '{"source":"demo"}', '2026-11-19 12:00:00'),
(22, 15, 'FAV', 13, 4, 2.00, '{"source":"demo"}', '2026-11-19 13:00:00'),
(23, 15, 'ORDER', 13, 4, 3.00, '{"source":"demo"}', '2026-11-22 12:00:00'),
(24, 16, 'VIEW', 18, 5, 1.00, '{"source":"demo"}', '2026-11-20 09:00:00'),
(25, 16, 'ORDER', 18, 5, 3.00, '{"source":"demo"}', '2026-11-23 15:00:00'),
(26, 2, 'VIEW', 25, 6, 1.00, '{"source":"demo"}', '2026-11-23 12:00:00'),
(27, 3, 'VIEW', 28, 7, 1.00, '{"source":"demo"}', '2026-11-24 20:00:00'),
(28, 3, 'SCORE', 28, 7, 5.00, '{"source":"demo"}', '2026-11-24 20:10:00');

INSERT INTO stat_daily (
  id, stat_date, user_total, user_new, dau, order_cnt, gmv, review_cnt, merchant_active, created_at
) VALUES
(8, '2026-11-17', 16, 6, 7, 0, 0.00, 0, 4, '2026-11-17 23:59:00'),
(9, '2026-11-18', 16, 0, 8, 0, 0.00, 0, 4, '2026-11-18 23:59:00'),
(10, '2026-11-19', 16, 0, 7, 0, 0.00, 2, 4, '2026-11-19 23:59:00'),
(11, '2026-11-20', 16, 0, 9, 0, 0.00, 2, 4, '2026-11-20 23:59:00'),
(12, '2026-11-21', 16, 0, 8, 0, 0.00, 1, 4, '2026-11-21 23:59:00'),
(13, '2026-11-22', 16, 0, 10, 1, 25.00, 1, 4, '2026-11-22 23:59:00'),
(14, '2026-11-23', 16, 0, 9, 1, 27.00, 1, 4, '2026-11-23 23:59:00');

INSERT INTO stat_merchant_daily (
  id, stat_date, merchant_id, order_cnt, sales_amount, avg_score, review_cnt, created_at
) VALUES
(22, '2026-11-22', 4, 1, 25.00, 4.50, 2, '2026-11-22 23:59:00'),
(23, '2026-11-22', 5, 0, 0.00, 4.50, 1, '2026-11-22 23:59:00'),
(24, '2026-11-22', 6, 0, 0.00, NULL, 0, '2026-11-22 23:59:00'),
(25, '2026-11-22', 7, 0, 0.00, NULL, 0, '2026-11-22 23:59:00'),
(26, '2026-11-23', 4, 0, 0.00, 4.50, 0, '2026-11-23 23:59:00'),
(27, '2026-11-23', 5, 1, 27.00, 4.33, 1, '2026-11-23 23:59:00'),
(28, '2026-11-23', 6, 0, 0.00, 5.00, 1, '2026-11-23 23:59:00'),
(29, '2026-11-23', 7, 0, 0.00, NULL, 0, '2026-11-23 23:59:00');


-- -----------------------------------------------------------------------------
-- M. 管理端看板扩充演示数据（2026-12-12 ~ 2026-12-18）
-- 新增 5 名演示学生、44 笔有效订单（PAID/ACCEPTED/COMPLETED）、对应订单明细与支付记录，
-- 并补充近 7 天的登录活动，使管理端默认时间范围的用户趋势、订单/实付趋势、
-- 分类销量占比与商家排行都有丰富的演示数据。
-- -----------------------------------------------------------------------------

INSERT INTO sys_user (
  id, phone, email, password_hash, nickname, avatar_url, gender, school, major, bio,
  privacy_feed, privacy_add_friend, status, role_id, last_login_at, created_at, updated_at, deleted,
  taste_tags, dislike_ingredients
) VALUES
(17, '13800000017', 'user17@campus.edu', '$2a$10$Ot2rQsqBnEajdhjbht19YOnB6iYLKcN8.177sx1I1Byv0OcInoq.O', '小许', '/uploads/demo/avatar3.jpg', 1, '某某大学', '软件工程', '爱尝鲜的新同学', 1, 1, 1, 1, '2026-12-17 19:50:00', '2026-12-12 07:50:00', '2026-12-12 07:50:00', 0, '辣,咸鲜', NULL),
(18, '13800000018', 'user18@campus.edu', '$2a$10$Ot2rQsqBnEajdhjbht19YOnB6iYLKcN8.177sx1I1Byv0OcInoq.O', '阿宁', '/uploads/demo/avatar6.jpg', 2, '某某大学', '软件工程', '每天一杯咖啡', 1, 1, 1, 1, '2026-12-18 11:25:00', '2026-12-14 07:55:00', '2026-12-14 07:55:00', 0, '甜,清淡', NULL),
(19, '13800000019', 'user19@campus.edu', '$2a$10$Ot2rQsqBnEajdhjbht19YOnB6iYLKcN8.177sx1I1Byv0OcInoq.O', '小唐', '/uploads/demo/avatar8.jpg', 1, '某某大学', '软件工程', '无辣不欢的川味爱好者', 1, 1, 1, 1, '2026-12-18 12:00:00', '2026-12-15 08:05:00', '2026-12-15 08:05:00', 0, '辣,咸鲜', NULL),
(20, '13800000020', 'user20@campus.edu', '$2a$10$Ot2rQsqBnEajdhjbht19YOnB6iYLKcN8.177sx1I1Byv0OcInoq.O', '阿哲', '/uploads/demo/avatar9.jpg', 1, '某某大学', '软件工程', '夜宵和盖浇饭都爱', 1, 1, 1, 1, '2026-12-18 12:35:00', '2026-12-16 08:10:00', '2026-12-16 08:10:00', 0, '咸鲜,香辣', NULL),
(21, '13800000021', 'user21@campus.edu', '$2a$10$Ot2rQsqBnEajdhjbht19YOnB6iYLKcN8.177sx1I1Byv0OcInoq.O', '小夏', '/uploads/demo/avatar10.jpg', 2, '某某大学', '软件工程', '甜品和奶茶续命', 1, 1, 1, 1, '2026-12-18 13:05:00', '2026-12-18 08:25:00', '2026-12-18 08:25:00', 0, '甜,鲜', NULL);

INSERT INTO sys_user_role (id, user_id, role_id, created_at) VALUES
(17, 17, 1, '2026-12-12 07:50:00'),
(18, 18, 1, '2026-12-14 07:55:00'),
(19, 19, 1, '2026-12-15 08:05:00'),
(20, 20, 1, '2026-12-16 08:10:00'),
(21, 21, 1, '2026-12-18 08:25:00');

-- 近 7 天登录日志（与订单活动对应的模拟活跃数据）
INSERT INTO sys_login_log (user_id, login_type, ip, user_agent, success, message, created_at) VALUES
(2, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-12 07:50:00'),
(3, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-12 08:35:00'),
(4, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-12 09:20:00'),
(5, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-12 10:05:00'),
(7, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-12 10:50:00'),
(17, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-12 11:25:00'),
(2, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-13 07:50:00'),
(3, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-13 08:35:00'),
(5, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-13 09:20:00'),
(6, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-13 10:05:00'),
(8, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-13 10:50:00'),
(15, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-13 11:25:00'),
(16, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-13 12:05:00'),
(17, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-13 12:40:00'),
(2, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-14 07:50:00'),
(4, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-14 08:35:00'),
(7, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-14 09:20:00'),
(15, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-14 10:05:00'),
(17, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-14 10:50:00'),
(18, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-14 11:25:00'),
(2, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-15 07:50:00'),
(3, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-15 08:35:00'),
(4, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-15 09:20:00'),
(5, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-15 10:05:00'),
(6, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-15 10:50:00'),
(11, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-15 11:25:00'),
(16, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-15 12:05:00'),
(18, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-15 12:40:00'),
(19, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-15 13:10:00'),
(2, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-16 07:50:00'),
(3, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-16 08:35:00'),
(5, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-16 09:20:00'),
(6, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-16 10:05:00'),
(8, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-16 10:50:00'),
(15, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-16 11:25:00'),
(17, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-16 12:05:00'),
(18, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-16 12:40:00'),
(19, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-16 13:10:00'),
(20, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-16 17:35:00'),
(1, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-17 07:50:00'),
(2, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-17 08:35:00'),
(3, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-17 09:20:00'),
(4, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-17 10:05:00'),
(5, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-17 10:50:00'),
(6, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-17 11:25:00'),
(7, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-17 12:05:00'),
(8, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-17 12:40:00'),
(11, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-17 13:10:00'),
(12, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-17 17:35:00'),
(13, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-17 18:10:00'),
(15, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-17 18:45:00'),
(16, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-17 19:15:00'),
(17, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-17 19:50:00'),
(18, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-17 20:20:00'),
(19, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-17 20:50:00'),
(20, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-17 21:15:00'),
(3, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-18 07:55:00'),
(4, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-18 08:30:00'),
(5, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-18 09:05:00'),
(6, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-18 09:40:00'),
(8, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-18 10:15:00'),
(15, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-18 10:50:00'),
(18, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-18 11:25:00'),
(19, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-18 12:00:00'),
(20, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-18 12:35:00'),
(21, 'PASSWORD', '127.0.0.1', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36', 1, '登录成功', '2026-12-18 13:05:00');

-- 让演示用户的最近登录时间与其最新模拟登录保持一致
UPDATE sys_user u
JOIN (
  SELECT user_id, MAX(created_at) AS last_at
  FROM sys_login_log
  WHERE success = 1 AND user_id IS NOT NULL
  GROUP BY user_id
) l ON l.user_id = u.id
SET u.last_login_at = l.last_at, u.updated_at = u.updated_at;

-- 订单主表（金额均为有效状态的订单，用于默认近 7 天看板）
INSERT INTO food_order (
  id, order_no, user_id, merchant_id, total_amount, discount_amount, pay_amount, campaign_id,
  status, delivery_type, delivery_address, remark, paid_at, accepted_at, completed_at,
  cancelled_at, cancel_reason, created_at, updated_at
) VALUES
(9, '2026121290001', 2, 1, 40.00, 0.00, 40.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-12-12 08:21:00', '2026-12-12 08:31:00', '2026-12-12 08:46:00', NULL, NULL, '2026-12-12 08:20:00', '2026-12-12 08:46:00'),
(10, '2026121290002', 4, 2, 31.00, 0.00, 31.00, NULL, 'COMPLETED', 2, '东区3号宿舍楼 215', NULL, '2026-12-12 11:36:00', '2026-12-12 11:46:00', '2026-12-12 12:20:00', NULL, NULL, '2026-12-12 11:35:00', '2026-12-12 12:20:00'),
(11, '2026121290003', 6, 4, 18.00, 0.00, 18.00, NULL, 'COMPLETED', 2, '西区2号宿舍楼 508', NULL, '2026-12-12 12:21:00', '2026-12-12 12:31:00', '2026-12-12 12:49:00', NULL, NULL, '2026-12-12 12:20:00', '2026-12-12 12:49:00'),
(12, '2026121290004', 16, 5, 51.00, 0.00, 51.00, NULL, 'COMPLETED', 2, '东区1号宿舍楼 302', NULL, '2026-12-12 18:11:00', '2026-12-12 18:21:00', '2026-12-12 18:50:00', NULL, NULL, '2026-12-12 18:10:00', '2026-12-12 18:50:00'),
(13, '2026121390001', 5, 1, 16.00, 0.00, 16.00, NULL, 'COMPLETED', 2, '西区2号宿舍楼 508', NULL, '2026-12-13 08:16:00', '2026-12-13 08:26:00', '2026-12-13 08:41:00', NULL, NULL, '2026-12-13 08:15:00', '2026-12-13 08:41:00'),
(14, '2026121390002', 15, 6, 17.00, 0.00, 17.00, NULL, 'COMPLETED', 2, '东区3号宿舍楼 215', NULL, '2026-12-13 10:26:00', '2026-12-13 10:34:00', '2026-12-13 10:49:00', NULL, NULL, '2026-12-13 10:25:00', '2026-12-13 10:49:00'),
(15, '2026121390003', 17, 7, 24.00, 0.00, 24.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-12-13 11:41:00', '2026-12-13 11:47:00', '2026-12-13 12:14:00', NULL, NULL, '2026-12-13 11:40:00', '2026-12-13 12:14:00'),
(16, '2026121390004', 3, 2, 29.00, 0.00, 29.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-12-13 12:16:00', '2026-12-13 12:22:00', '2026-12-13 12:51:00', NULL, NULL, '2026-12-13 12:15:00', '2026-12-13 12:51:00'),
(17, '2026121390005', 5, 4, 21.00, 0.00, 21.00, NULL, 'COMPLETED', 2, '西区2号宿舍楼 508', NULL, '2026-12-13 17:46:00', '2026-12-13 17:51:00', '2026-12-13 18:26:00', NULL, NULL, '2026-12-13 17:45:00', '2026-12-13 18:26:00'),
(18, '2026121390006', 15, 5, 27.00, 0.00, 27.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-12-13 19:06:00', '2026-12-13 19:11:00', '2026-12-13 19:38:00', NULL, NULL, '2026-12-13 19:05:00', '2026-12-13 19:38:00'),
(19, '2026121490001', 16, 4, 43.00, 0.00, 43.00, NULL, 'COMPLETED', 2, '西区2号宿舍楼 508', NULL, '2026-12-14 09:06:00', '2026-12-14 09:17:00', '2026-12-14 09:48:00', NULL, NULL, '2026-12-14 09:05:00', '2026-12-14 09:48:00'),
(20, '2026121490002', 18, 1, 68.00, 0.00, 68.00, NULL, 'COMPLETED', 2, '东区3号宿舍楼 215', NULL, '2026-12-14 11:21:00', '2026-12-14 11:32:00', '2026-12-14 11:53:00', NULL, NULL, '2026-12-14 11:20:00', '2026-12-14 11:53:00'),
(21, '2026121490003', 3, 5, 12.00, 0.00, 12.00, NULL, 'COMPLETED', 2, '东区3号宿舍楼 215', NULL, '2026-12-14 12:11:00', '2026-12-14 12:18:00', '2026-12-14 12:48:00', NULL, NULL, '2026-12-14 12:10:00', '2026-12-14 12:48:00'),
(22, '2026121490004', 5, 7, 27.00, 0.00, 27.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-12-14 17:51:00', '2026-12-14 18:01:00', '2026-12-14 18:36:00', NULL, NULL, '2026-12-14 17:50:00', '2026-12-14 18:36:00'),
(23, '2026121490005', 15, 6, 15.00, 0.00, 15.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-12-14 19:31:00', '2026-12-14 19:38:00', '2026-12-14 19:56:00', NULL, NULL, '2026-12-14 19:30:00', '2026-12-14 19:56:00'),
(24, '2026121590001', 2, 1, 28.00, 0.00, 28.00, NULL, 'COMPLETED', 2, '西区2号宿舍楼 508', NULL, '2026-12-15 07:56:00', '2026-12-15 08:03:00', '2026-12-15 08:42:00', NULL, NULL, '2026-12-15 07:55:00', '2026-12-15 08:42:00'),
(25, '2026121590002', 3, 2, 22.00, 0.00, 22.00, NULL, 'COMPLETED', 2, '南区5号宿舍楼 106', NULL, '2026-12-15 09:16:00', '2026-12-15 09:24:00', '2026-12-15 10:00:00', NULL, NULL, '2026-12-15 09:15:00', '2026-12-15 10:00:00'),
(26, '2026121590003', 5, 4, 15.00, 0.00, 15.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-12-15 10:36:00', '2026-12-15 10:46:00', '2026-12-15 11:12:00', NULL, NULL, '2026-12-15 10:35:00', '2026-12-15 11:12:00'),
(27, '2026121590004', 15, 5, 27.00, 0.00, 27.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-12-15 11:31:00', '2026-12-15 11:41:00', '2026-12-15 12:11:00', NULL, NULL, '2026-12-15 11:30:00', '2026-12-15 12:11:00'),
(28, '2026121590005', 17, 6, 9.00, 0.00, 9.00, NULL, 'COMPLETED', 2, '南区5号宿舍楼 106', NULL, '2026-12-15 12:06:00', '2026-12-15 12:17:00', '2026-12-15 12:44:00', NULL, NULL, '2026-12-15 12:05:00', '2026-12-15 12:44:00'),
(29, '2026121590006', 19, 7, 34.00, 0.00, 34.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-12-15 12:46:00', '2026-12-15 12:52:00', '2026-12-15 13:24:00', NULL, NULL, '2026-12-15 12:45:00', '2026-12-15 13:24:00'),
(30, '2026121590007', 3, 1, 14.00, 0.00, 14.00, NULL, 'COMPLETED', 2, '西区2号宿舍楼 508', NULL, '2026-12-15 17:31:00', '2026-12-15 17:38:00', '2026-12-15 18:17:00', NULL, NULL, '2026-12-15 17:30:00', '2026-12-15 18:17:00'),
(31, '2026121590008', 5, 4, 52.00, 0.00, 52.00, NULL, 'COMPLETED', 2, '东区3号宿舍楼 215', NULL, '2026-12-15 18:41:00', '2026-12-15 18:48:00', '2026-12-15 19:04:00', NULL, NULL, '2026-12-15 18:40:00', '2026-12-15 19:04:00'),
(32, '2026121690001', 3, 2, 9.00, 0.00, 9.00, NULL, 'COMPLETED', 2, '东区3号宿舍楼 215', NULL, '2026-12-16 08:11:00', '2026-12-16 08:22:00', '2026-12-16 09:00:00', NULL, NULL, '2026-12-16 08:10:00', '2026-12-16 09:00:00'),
(33, '2026121690002', 5, 4, 30.00, 0.00, 30.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-12-16 09:21:00', '2026-12-16 09:32:00', '2026-12-16 10:01:00', NULL, NULL, '2026-12-16 09:20:00', '2026-12-16 10:01:00'),
(34, '2026121690003', 15, 1, 28.00, 0.00, 28.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-12-16 10:31:00', '2026-12-16 10:41:00', '2026-12-16 11:19:00', NULL, NULL, '2026-12-16 10:30:00', '2026-12-16 11:19:00'),
(35, '2026121690004', 17, 6, 26.00, 0.00, 26.00, NULL, 'COMPLETED', 2, '东区3号宿舍楼 215', NULL, '2026-12-16 11:36:00', '2026-12-16 11:46:00', '2026-12-16 12:20:00', NULL, NULL, '2026-12-16 11:35:00', '2026-12-16 12:20:00'),
(36, '2026121690005', 19, 5, 28.00, 0.00, 28.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-12-16 12:11:00', '2026-12-16 12:19:00', '2026-12-16 12:42:00', NULL, NULL, '2026-12-16 12:10:00', '2026-12-16 12:42:00'),
(37, '2026121690006', 2, 7, 25.00, 0.00, 25.00, NULL, 'COMPLETED', 2, '南区5号宿舍楼 106', NULL, '2026-12-16 12:51:00', '2026-12-16 12:58:00', '2026-12-16 13:29:00', NULL, NULL, '2026-12-16 12:50:00', '2026-12-16 13:29:00'),
(38, '2026121690007', 4, 4, 49.00, 0.00, 49.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-12-16 18:26:00', '2026-12-16 18:36:00', '2026-12-16 19:12:00', NULL, NULL, '2026-12-16 18:25:00', '2026-12-16 19:12:00'),
(39, '2026121790001', 6, 1, 32.00, 0.00, 32.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-12-17 08:06:00', '2026-12-17 08:15:00', '2026-12-17 08:50:00', NULL, NULL, '2026-12-17 08:05:00', '2026-12-17 08:50:00'),
(40, '2026121790002', 16, 4, 21.00, 0.00, 21.00, NULL, 'COMPLETED', 2, '东区1号宿舍楼 302', NULL, '2026-12-17 09:11:00', '2026-12-17 09:17:00', '2026-12-17 09:57:00', NULL, NULL, '2026-12-17 09:10:00', '2026-12-17 09:57:00'),
(41, '2026121790003', 18, 6, 7.00, 0.00, 7.00, NULL, 'COMPLETED', 2, '南区5号宿舍楼 106', NULL, '2026-12-17 10:16:00', '2026-12-17 10:23:00', '2026-12-17 11:00:00', NULL, NULL, '2026-12-17 10:15:00', '2026-12-17 11:00:00'),
(42, '2026121790004', 20, 5, 25.00, 0.00, 25.00, NULL, 'COMPLETED', 2, '东区1号宿舍楼 302', NULL, '2026-12-17 11:21:00', '2026-12-17 11:28:00', '2026-12-17 11:57:00', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:57:00'),
(43, '2026121790005', 3, 2, 84.00, 0.00, 84.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-12-17 12:01:00', '2026-12-17 12:09:00', '2026-12-17 12:39:00', NULL, NULL, '2026-12-17 12:00:00', '2026-12-17 12:39:00'),
(44, '2026121790006', 5, 7, 48.00, 0.00, 48.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-12-17 12:41:00', '2026-12-17 12:46:00', '2026-12-17 13:12:00', NULL, NULL, '2026-12-17 12:40:00', '2026-12-17 13:12:00'),
(45, '2026121790007', 15, 1, 26.00, 0.00, 26.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-12-17 17:26:00', '2026-12-17 17:35:00', '2026-12-17 17:51:00', NULL, NULL, '2026-12-17 17:25:00', '2026-12-17 17:51:00'),
(46, '2026121790008', 17, 4, 36.00, 0.00, 36.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-12-17 18:21:00', '2026-12-17 18:32:00', '2026-12-17 19:03:00', NULL, NULL, '2026-12-17 18:20:00', '2026-12-17 19:03:00'),
(47, '2026121790009', 19, 6, 30.00, 0.00, 30.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-12-17 19:36:00', '2026-12-17 19:43:00', '2026-12-17 20:08:00', NULL, NULL, '2026-12-17 19:35:00', '2026-12-17 20:08:00'),
(48, '2026121890001', 17, 5, 24.00, 0.00, 24.00, NULL, 'COMPLETED', 1, NULL, NULL, '2026-12-18 08:11:00', '2026-12-18 08:19:00', '2026-12-18 08:41:00', NULL, NULL, '2026-12-18 08:10:00', '2026-12-18 08:41:00'),
(49, '2026121890002', 18, 2, 31.00, 0.00, 31.00, NULL, 'COMPLETED', 2, '南区5号宿舍楼 106', NULL, '2026-12-18 09:16:00', '2026-12-18 09:23:00', '2026-12-18 09:49:00', NULL, NULL, '2026-12-18 09:15:00', '2026-12-18 09:49:00'),
(50, '2026121890003', 20, 1, 26.00, 0.00, 26.00, NULL, 'ACCEPTED', 2, '西区2号宿舍楼 508', NULL, '2026-12-18 10:21:00', '2026-12-18 10:27:00', NULL, NULL, NULL, '2026-12-18 10:20:00', '2026-12-18 10:27:00'),
(51, '2026121890004', 2, 7, 25.00, 0.00, 25.00, NULL, 'ACCEPTED', 2, '南区5号宿舍楼 106', NULL, '2026-12-18 11:21:00', '2026-12-18 11:26:00', NULL, NULL, NULL, '2026-12-18 11:20:00', '2026-12-18 11:26:00'),
(52, '2026121890005', 4, 4, 42.00, 0.00, 42.00, NULL, 'PAID', 1, NULL, NULL, '2026-12-18 12:16:00', NULL, NULL, NULL, NULL, '2026-12-18 12:15:00', '2026-12-18 12:16:00');

-- 订单明细（菜名/单价均为下单时快照，order_item.amount 合计 = food_order.total_amount）
INSERT INTO order_item (id, order_id, food_id, food_name, unit_price, quantity, amount) VALUES
(15, 9, 1, '番茄炒蛋盖饭', 12.00, 1, 12.00),
(16, 9, 3, '香辣鸡腿面', 14.00, 2, 28.00),
(17, 10, 7, '鲜榨橙汁', 9.00, 1, 9.00),
(18, 10, 5, '牛油果鸡胸沙拉', 22.00, 1, 22.00),
(19, 11, 15, '麻婆豆腐盖饭', 12.00, 1, 12.00),
(20, 11, 17, '酸辣汤', 6.00, 1, 6.00),
(21, 12, 22, '珍珠奶茶', 10.00, 2, 20.00),
(22, 12, 19, '拿铁', 15.00, 1, 15.00),
(23, 12, 21, '提拉米苏杯', 16.00, 1, 16.00),
(24, 13, 2, '红烧肉盖饭', 16.00, 1, 16.00),
(25, 14, 27, '葱油拌面', 10.00, 1, 10.00),
(26, 14, 24, '南瓜小米粥', 7.00, 1, 7.00),
(27, 15, 28, '杨枝甘露', 14.00, 1, 14.00),
(28, 15, 29, '双皮奶', 10.00, 1, 10.00),
(29, 16, 6, '意式肉酱面', 20.00, 1, 20.00),
(30, 16, 7, '鲜榨橙汁', 9.00, 1, 9.00),
(31, 17, 14, '宫保鸡丁盖饭', 15.00, 1, 15.00),
(32, 17, 17, '酸辣汤', 6.00, 1, 6.00),
(33, 18, 19, '拿铁', 15.00, 1, 15.00),
(34, 18, 20, '芝士可颂', 12.00, 1, 12.00),
(35, 19, 13, '鱼香肉丝盖饭', 15.00, 1, 15.00),
(36, 19, 16, '水煮牛肉', 28.00, 1, 28.00),
(37, 20, 1, '番茄炒蛋盖饭', 12.00, 2, 24.00),
(38, 20, 2, '红烧肉盖饭', 16.00, 1, 16.00),
(39, 20, 3, '香辣鸡腿面', 14.00, 2, 28.00),
(40, 21, 18, '美式咖啡', 12.00, 1, 12.00),
(41, 22, 32, '奥利奥奶昔', 13.00, 1, 13.00),
(42, 22, 28, '杨枝甘露', 14.00, 1, 14.00),
(43, 23, 25, '牛肉粉', 15.00, 1, 15.00),
(44, 24, 1, '番茄炒蛋盖饭', 12.00, 1, 12.00),
(45, 24, 2, '红烧肉盖饭', 16.00, 1, 16.00),
(46, 25, 5, '牛油果鸡胸沙拉', 22.00, 1, 22.00),
(47, 26, 14, '宫保鸡丁盖饭', 15.00, 1, 15.00),
(48, 27, 19, '拿铁', 15.00, 1, 15.00),
(49, 27, 18, '美式咖啡', 12.00, 1, 12.00),
(50, 28, 23, '皮蛋瘦肉粥', 9.00, 1, 9.00),
(51, 29, 29, '双皮奶', 10.00, 2, 20.00),
(52, 29, 28, '杨枝甘露', 14.00, 1, 14.00),
(53, 30, 3, '香辣鸡腿面', 14.00, 1, 14.00),
(54, 31, 16, '水煮牛肉', 28.00, 1, 28.00),
(55, 31, 15, '麻婆豆腐盖饭', 12.00, 1, 12.00),
(56, 31, 17, '酸辣汤', 6.00, 2, 12.00),
(57, 32, 7, '鲜榨橙汁', 9.00, 1, 9.00),
(58, 33, 13, '鱼香肉丝盖饭', 15.00, 1, 15.00),
(59, 33, 14, '宫保鸡丁盖饭', 15.00, 1, 15.00),
(60, 34, 2, '红烧肉盖饭', 16.00, 1, 16.00),
(61, 34, 1, '番茄炒蛋盖饭', 12.00, 1, 12.00),
(62, 35, 23, '皮蛋瘦肉粥', 9.00, 1, 9.00),
(63, 35, 27, '葱油拌面', 10.00, 1, 10.00),
(64, 35, 24, '南瓜小米粥', 7.00, 1, 7.00),
(65, 36, 20, '芝士可颂', 12.00, 1, 12.00),
(66, 36, 21, '提拉米苏杯', 16.00, 1, 16.00),
(67, 37, 32, '奥利奥奶昔', 13.00, 1, 13.00),
(68, 37, 31, '手打柠檬茶', 12.00, 1, 12.00),
(69, 38, 16, '水煮牛肉', 28.00, 1, 28.00),
(70, 38, 17, '酸辣汤', 6.00, 1, 6.00),
(71, 38, 13, '鱼香肉丝盖饭', 15.00, 1, 15.00),
(72, 39, 2, '红烧肉盖饭', 16.00, 2, 32.00),
(73, 40, 13, '鱼香肉丝盖饭', 15.00, 1, 15.00),
(74, 40, 17, '酸辣汤', 6.00, 1, 6.00),
(75, 41, 24, '南瓜小米粥', 7.00, 1, 7.00),
(76, 42, 19, '拿铁', 15.00, 1, 15.00),
(77, 42, 22, '珍珠奶茶', 10.00, 1, 10.00),
(78, 43, 5, '牛油果鸡胸沙拉', 22.00, 2, 44.00),
(79, 43, 6, '意式肉酱面', 20.00, 2, 40.00),
(80, 44, 28, '杨枝甘露', 14.00, 2, 28.00),
(81, 44, 29, '双皮奶', 10.00, 2, 20.00),
(82, 45, 1, '番茄炒蛋盖饭', 12.00, 1, 12.00),
(83, 45, 3, '香辣鸡腿面', 14.00, 1, 14.00),
(84, 46, 17, '酸辣汤', 6.00, 1, 6.00),
(85, 46, 14, '宫保鸡丁盖饭', 15.00, 2, 30.00),
(86, 47, 25, '牛肉粉', 15.00, 2, 30.00),
(87, 48, 20, '芝士可颂', 12.00, 1, 12.00),
(88, 48, 18, '美式咖啡', 12.00, 1, 12.00),
(89, 49, 7, '鲜榨橙汁', 9.00, 1, 9.00),
(90, 49, 5, '牛油果鸡胸沙拉', 22.00, 1, 22.00),
(91, 50, 1, '番茄炒蛋盖饭', 12.00, 1, 12.00),
(92, 50, 3, '香辣鸡腿面', 14.00, 1, 14.00),
(93, 51, 32, '奥利奥奶昔', 13.00, 1, 13.00),
(94, 51, 31, '手打柠檬茶', 12.00, 1, 12.00),
(95, 52, 15, '麻婆豆腐盖饭', 12.00, 1, 12.00),
(96, 52, 14, '宫保鸡丁盖饭', 15.00, 2, 30.00);

-- 支付记录（MOCK 支付，全部成功，金额与订单实付一致）
INSERT INTO payment_record (id, order_id, order_no, pay_channel, trade_no, amount, status, callback_raw, paid_at, created_at) VALUES
(8, 9, '2026121290001', 'MOCK', 'MOCK2026121290001', 40.00, 1, '{"result":"SUCCESS"}', '2026-12-12 08:21:00', '2026-12-12 08:21:00'),
(9, 10, '2026121290002', 'MOCK', 'MOCK2026121290002', 31.00, 1, '{"result":"SUCCESS"}', '2026-12-12 11:36:00', '2026-12-12 11:36:00'),
(10, 11, '2026121290003', 'MOCK', 'MOCK2026121290003', 18.00, 1, '{"result":"SUCCESS"}', '2026-12-12 12:21:00', '2026-12-12 12:21:00'),
(11, 12, '2026121290004', 'MOCK', 'MOCK2026121290004', 51.00, 1, '{"result":"SUCCESS"}', '2026-12-12 18:11:00', '2026-12-12 18:11:00'),
(12, 13, '2026121390001', 'MOCK', 'MOCK2026121390001', 16.00, 1, '{"result":"SUCCESS"}', '2026-12-13 08:16:00', '2026-12-13 08:16:00'),
(13, 14, '2026121390002', 'MOCK', 'MOCK2026121390002', 17.00, 1, '{"result":"SUCCESS"}', '2026-12-13 10:26:00', '2026-12-13 10:26:00'),
(14, 15, '2026121390003', 'MOCK', 'MOCK2026121390003', 24.00, 1, '{"result":"SUCCESS"}', '2026-12-13 11:41:00', '2026-12-13 11:41:00'),
(15, 16, '2026121390004', 'MOCK', 'MOCK2026121390004', 29.00, 1, '{"result":"SUCCESS"}', '2026-12-13 12:16:00', '2026-12-13 12:16:00'),
(16, 17, '2026121390005', 'MOCK', 'MOCK2026121390005', 21.00, 1, '{"result":"SUCCESS"}', '2026-12-13 17:46:00', '2026-12-13 17:46:00'),
(17, 18, '2026121390006', 'MOCK', 'MOCK2026121390006', 27.00, 1, '{"result":"SUCCESS"}', '2026-12-13 19:06:00', '2026-12-13 19:06:00'),
(18, 19, '2026121490001', 'MOCK', 'MOCK2026121490001', 43.00, 1, '{"result":"SUCCESS"}', '2026-12-14 09:06:00', '2026-12-14 09:06:00'),
(19, 20, '2026121490002', 'MOCK', 'MOCK2026121490002', 68.00, 1, '{"result":"SUCCESS"}', '2026-12-14 11:21:00', '2026-12-14 11:21:00'),
(20, 21, '2026121490003', 'MOCK', 'MOCK2026121490003', 12.00, 1, '{"result":"SUCCESS"}', '2026-12-14 12:11:00', '2026-12-14 12:11:00'),
(21, 22, '2026121490004', 'MOCK', 'MOCK2026121490004', 27.00, 1, '{"result":"SUCCESS"}', '2026-12-14 17:51:00', '2026-12-14 17:51:00'),
(22, 23, '2026121490005', 'MOCK', 'MOCK2026121490005', 15.00, 1, '{"result":"SUCCESS"}', '2026-12-14 19:31:00', '2026-12-14 19:31:00'),
(23, 24, '2026121590001', 'MOCK', 'MOCK2026121590001', 28.00, 1, '{"result":"SUCCESS"}', '2026-12-15 07:56:00', '2026-12-15 07:56:00'),
(24, 25, '2026121590002', 'MOCK', 'MOCK2026121590002', 22.00, 1, '{"result":"SUCCESS"}', '2026-12-15 09:16:00', '2026-12-15 09:16:00'),
(25, 26, '2026121590003', 'MOCK', 'MOCK2026121590003', 15.00, 1, '{"result":"SUCCESS"}', '2026-12-15 10:36:00', '2026-12-15 10:36:00'),
(26, 27, '2026121590004', 'MOCK', 'MOCK2026121590004', 27.00, 1, '{"result":"SUCCESS"}', '2026-12-15 11:31:00', '2026-12-15 11:31:00'),
(27, 28, '2026121590005', 'MOCK', 'MOCK2026121590005', 9.00, 1, '{"result":"SUCCESS"}', '2026-12-15 12:06:00', '2026-12-15 12:06:00'),
(28, 29, '2026121590006', 'MOCK', 'MOCK2026121590006', 34.00, 1, '{"result":"SUCCESS"}', '2026-12-15 12:46:00', '2026-12-15 12:46:00'),
(29, 30, '2026121590007', 'MOCK', 'MOCK2026121590007', 14.00, 1, '{"result":"SUCCESS"}', '2026-12-15 17:31:00', '2026-12-15 17:31:00'),
(30, 31, '2026121590008', 'MOCK', 'MOCK2026121590008', 52.00, 1, '{"result":"SUCCESS"}', '2026-12-15 18:41:00', '2026-12-15 18:41:00'),
(31, 32, '2026121690001', 'MOCK', 'MOCK2026121690001', 9.00, 1, '{"result":"SUCCESS"}', '2026-12-16 08:11:00', '2026-12-16 08:11:00'),
(32, 33, '2026121690002', 'MOCK', 'MOCK2026121690002', 30.00, 1, '{"result":"SUCCESS"}', '2026-12-16 09:21:00', '2026-12-16 09:21:00'),
(33, 34, '2026121690003', 'MOCK', 'MOCK2026121690003', 28.00, 1, '{"result":"SUCCESS"}', '2026-12-16 10:31:00', '2026-12-16 10:31:00'),
(34, 35, '2026121690004', 'MOCK', 'MOCK2026121690004', 26.00, 1, '{"result":"SUCCESS"}', '2026-12-16 11:36:00', '2026-12-16 11:36:00'),
(35, 36, '2026121690005', 'MOCK', 'MOCK2026121690005', 28.00, 1, '{"result":"SUCCESS"}', '2026-12-16 12:11:00', '2026-12-16 12:11:00'),
(36, 37, '2026121690006', 'MOCK', 'MOCK2026121690006', 25.00, 1, '{"result":"SUCCESS"}', '2026-12-16 12:51:00', '2026-12-16 12:51:00'),
(37, 38, '2026121690007', 'MOCK', 'MOCK2026121690007', 49.00, 1, '{"result":"SUCCESS"}', '2026-12-16 18:26:00', '2026-12-16 18:26:00'),
(38, 39, '2026121790001', 'MOCK', 'MOCK2026121790001', 32.00, 1, '{"result":"SUCCESS"}', '2026-12-17 08:06:00', '2026-12-17 08:06:00'),
(39, 40, '2026121790002', 'MOCK', 'MOCK2026121790002', 21.00, 1, '{"result":"SUCCESS"}', '2026-12-17 09:11:00', '2026-12-17 09:11:00'),
(40, 41, '2026121790003', 'MOCK', 'MOCK2026121790003', 7.00, 1, '{"result":"SUCCESS"}', '2026-12-17 10:16:00', '2026-12-17 10:16:00'),
(41, 42, '2026121790004', 'MOCK', 'MOCK2026121790004', 25.00, 1, '{"result":"SUCCESS"}', '2026-12-17 11:21:00', '2026-12-17 11:21:00'),
(42, 43, '2026121790005', 'MOCK', 'MOCK2026121790005', 84.00, 1, '{"result":"SUCCESS"}', '2026-12-17 12:01:00', '2026-12-17 12:01:00'),
(43, 44, '2026121790006', 'MOCK', 'MOCK2026121790006', 48.00, 1, '{"result":"SUCCESS"}', '2026-12-17 12:41:00', '2026-12-17 12:41:00'),
(44, 45, '2026121790007', 'MOCK', 'MOCK2026121790007', 26.00, 1, '{"result":"SUCCESS"}', '2026-12-17 17:26:00', '2026-12-17 17:26:00'),
(45, 46, '2026121790008', 'MOCK', 'MOCK2026121790008', 36.00, 1, '{"result":"SUCCESS"}', '2026-12-17 18:21:00', '2026-12-17 18:21:00'),
(46, 47, '2026121790009', 'MOCK', 'MOCK2026121790009', 30.00, 1, '{"result":"SUCCESS"}', '2026-12-17 19:36:00', '2026-12-17 19:36:00'),
(47, 48, '2026121890001', 'MOCK', 'MOCK2026121890001', 24.00, 1, '{"result":"SUCCESS"}', '2026-12-18 08:11:00', '2026-12-18 08:11:00'),
(48, 49, '2026121890002', 'MOCK', 'MOCK2026121890002', 31.00, 1, '{"result":"SUCCESS"}', '2026-12-18 09:16:00', '2026-12-18 09:16:00'),
(49, 50, '2026121890003', 'MOCK', 'MOCK2026121890003', 26.00, 1, '{"result":"SUCCESS"}', '2026-12-18 10:21:00', '2026-12-18 10:21:00'),
(50, 51, '2026121890004', 'MOCK', 'MOCK2026121890004', 25.00, 1, '{"result":"SUCCESS"}', '2026-12-18 11:21:00', '2026-12-18 11:21:00'),
(51, 52, '2026121890005', 'MOCK', 'MOCK2026121890005', 42.00, 1, '{"result":"SUCCESS"}', '2026-12-18 12:16:00', '2026-12-18 12:16:00');

-- 日统计表（供管理端“导出 CSV”使用，与上述模拟用户/登录/订单数据对应）
INSERT INTO stat_daily (id, stat_date, user_total, user_new, dau, order_cnt, gmv, review_cnt, merchant_active, created_at) VALUES
(15, '2026-12-12', 17, 1, 6, 4, 140.00, 0, 4, '2026-12-12 23:59:00'),
(16, '2026-12-13', 17, 0, 8, 6, 134.00, 0, 6, '2026-12-13 23:59:00'),
(17, '2026-12-14', 18, 1, 6, 5, 165.00, 0, 5, '2026-12-14 23:59:00'),
(18, '2026-12-15', 19, 1, 9, 8, 201.00, 0, 6, '2026-12-15 23:59:00'),
(19, '2026-12-16', 20, 1, 10, 7, 195.00, 0, 6, '2026-12-16 23:59:00'),
(20, '2026-12-17', 20, 0, 17, 9, 309.00, 0, 6, '2026-12-17 23:59:00'),
(21, '2026-12-18', 21, 1, 10, 5, 148.00, 0, 5, '2026-12-18 23:59:00');

COMMIT;

-- =============================================================================
-- 三、演示口味 / 食材标签初始化
-- =============================================================================
START TRANSACTION;
UPDATE sys_user SET
  taste_tags = '辣,咸鲜',
  dislike_ingredients = '香菜,折耳根'
WHERE id = 1;

UPDATE sys_user SET
  taste_tags = '清淡,鲜',
  dislike_ingredients = '肥肉,动物内脏'
WHERE id = 2;

UPDATE food_item SET
  taste_tags = '咸鲜,微甜',
  ingredients = '番茄,鸡蛋,米饭'
WHERE id = 1;

UPDATE food_item SET
  taste_tags = '咸甜,浓郁',
  ingredients = '五花肉,米饭,青菜'
WHERE id = 2;

UPDATE food_item SET
  taste_tags = '咸香,酥脆',
  ingredients = '面粉,鸡蛋,生菜'
WHERE id = 3;
COMMIT;

-- =============================================================================
-- 四、登录日志回填
-- 用 sys_user.last_login_at 为没有任何登录日志的用户补一条历史登录记录，
-- 供管理端活跃/留存统计使用；仅当用户没有任何登录日志时补一条，可重复执行。
-- =============================================================================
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
