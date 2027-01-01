package com.campus.food.campusfood.vo;

import java.math.BigDecimal;

import lombok.Data;

/**
 * 商家菜品销售统计（按菜品聚合的订单数、销量与销售额）。
 *
 * @author yang
 * @since 2026-12-18
 */
@Data
public class OrderFoodStatVO {

    private Long foodId;

    private String foodName;

    /** 菜品所属分类，查不到时为「未分类」 */
    private String categoryName;

    /** 包含该菜品的有效订单数 */
    private Long orderCount;

    private Long quantity;

    private BigDecimal amount;
}
