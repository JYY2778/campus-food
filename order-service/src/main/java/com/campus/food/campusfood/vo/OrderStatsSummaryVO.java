package com.campus.food.campusfood.vo;

import java.math.BigDecimal;

import lombok.Data;

/**
 * 商家订单统计汇总。
 *
 * @author yang
 * @since 2026-12-18
 */
@Data
public class OrderStatsSummaryVO {

    /** 有效订单数：已支付、已接单、已完成 */
    private Long orderCount;

    /** 有效订单实付金额合计 */
    private BigDecimal payAmount;
}
