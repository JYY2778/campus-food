package com.campus.food.campusfood.vo;

import java.math.BigDecimal;
import java.util.List;

import lombok.Data;

/**
 * 商家订单统计面板：汇总 + 每日趋势 + 分类销量 + 热销菜品 + 完整菜品明细。
 *
 * @author yang
 * @since 2026-12-18
 */
@Data
public class MerchantOrderStatsVO {

    private String from;

    private String to;

    private Long orderCount;

    private BigDecimal payAmount;

    /** 当前待接单数量，不受统计日期限制 */
    private Long pendingCount;

    private List<OrderDailyStatVO> daily;

    private List<OrderCategoryStatVO> categories;

    private List<OrderFoodStatVO> topFoods;

    /** 区间内全部菜品的销售明细（按销量倒序），供商家查看更细的统计 */
    private List<OrderFoodStatVO> foods;
}
