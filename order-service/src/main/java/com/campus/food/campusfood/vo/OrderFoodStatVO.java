package com.campus.food.campusfood.vo;

import java.math.BigDecimal;

import lombok.Data;

/**
 * 商家热销菜品统计。
 *
 * @author yang
 * @since 2026-12-18
 */
@Data
public class OrderFoodStatVO {

    private String foodName;

    private Long quantity;

    private BigDecimal amount;
}
