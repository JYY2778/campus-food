package com.campus.food.campusfood.service.impl;

import java.time.ZoneId;

/**
 * 拼单约饭共享常量：活动/成员状态、角色、字段上限与分页默认值。
 *
 * <p>拆分后由支撑、查询、命令、反馈等 Bean 共用，避免各处重复魔法值。
 *
 * @author yang
 * @since 2026-11-02
 */
public final class MealActivityConstants {

    /** 0 报名中 */
    public static final int STATUS_SIGNUP = 0;
    /** 1 已满 */
    public static final int STATUS_FULL = 1;
    /** 2 进行中 */
    public static final int STATUS_ONGOING = 2;
    /** 3 已结束 */
    public static final int STATUS_ENDED = 3;
    /** 4 已取消 */
    public static final int STATUS_CANCELLED = 4;
    /** 5 已截止：报名截止时间已到，但还没到开饭时间 */
    public static final int STATUS_CLOSED = 5;

    /** 成员：已报名 */
    public static final int MEMBER_JOINED = 1;
    /** 成员：已退出 */
    public static final int MEMBER_QUIT = 2;
    /** 成员：被移除 */
    public static final int MEMBER_REMOVED = 3;

    /** 0 普通成员 / 1 发起人 */
    public static final int ROLE_MEMBER = 0;
    public static final int ROLE_CREATOR = 1;

    /** 登录角色：学生用户 */
    public static final int ROLE_USER = 1;

    /** 标题、地点、类型、说明、取消原因、反馈内容的长度上限 */
    public static final int TITLE_MAX = 128;
    public static final int PLACE_MAX = 255;
    public static final int FOOD_TYPE_MAX = 64;
    public static final int DESC_MAX = 1000;
    public static final int REASON_MAX = 255;
    public static final int CONTENT_MAX = 500;

    /** 人数上下限与分页默认值 */
    public static final int MIN_MEMBERS = 2;
    public static final int MAX_MEMBERS = 50;
    public static final int DEFAULT_PAGE = 1;
    public static final int DEFAULT_SIZE = 10;
    public static final int MAX_PAGE_SIZE = 50;

    /** 活动时间按北京时间落库、比较 */
    public static final ZoneId ZONE_SHANGHAI = ZoneId.of("Asia/Shanghai");

    private MealActivityConstants() {
    }
}
