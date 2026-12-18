package com.campus.food.campusfood.vo;

import java.math.BigDecimal;

import lombok.Data;

/**
 * 平台每日运营趋势：注册、活跃、订单与交易额。
 *
 * @author yang
 * @since 2026-12-18
 */
@Data
public class AdminStatsTrendVO {

    /** yyyy-MM-dd */
    private String statDate;

    /** 当日新注册用户 */
    private Long newUsers;

    /** 当日有成功登录的用户数 */
    private Long activeUsers;

    /** 当日有效订单数 */
    private Long orderCount;

    /** 当日有效订单实付金额 */
    private BigDecimal payAmount;
}
