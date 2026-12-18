package com.campus.food.campusfood.vo;

import java.math.BigDecimal;

import lombok.Data;

/**
 * 商家每日订单统计。
 *
 * @author yang
 * @since 2026-12-18
 */
@Data
public class OrderDailyStatVO {

    /** yyyy-MM-dd */
    private String statDate;

    private Long orderCount;

    private BigDecimal payAmount;
}
