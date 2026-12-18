package com.campus.food.campusfood.vo;

import lombok.Data;

/**
 * 新用户 7 日留存统计。
 *
 * @author yang
 * @since 2026-12-18
 */
@Data
public class AdminStatsRetentionVO {

    /** 区间内新注册用户数 */
    private Long cohortCount;

    /** 注册后 7 日内有再次登录的用户数 */
    private Long retainedCount;
}
