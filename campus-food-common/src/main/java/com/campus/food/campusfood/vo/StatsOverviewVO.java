package com.campus.food.campusfood.vo;

import java.math.BigDecimal;

import lombok.Data;

/**
 * 平台数据总览，对应 {@code GET /admin/stats/overview}。
 *
 * @author yang
 * @since 2026-11-24
 */
@Data
public class StatsOverviewVO {

    /**
     * 用户总数（不含逻辑删除）
     */
    private Long userCount;

    /**
     * 商家总数（不含逻辑删除）
     */
    private Long merchantCount;

    /**
     * 订单总数
     */
    private Long orderCount;

    /**
     * 已支付订单实付总额
     */
    private BigDecimal payAmount;

}