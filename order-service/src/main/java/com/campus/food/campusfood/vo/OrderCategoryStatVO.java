package com.campus.food.campusfood.vo;

import java.math.BigDecimal;

import lombok.Data;

/**
 * 商家按菜品分类统计销量。
 *
 * @author yang
 * @since 2026-12-18
 */
@Data
public class OrderCategoryStatVO {

    private String categoryName;

    private Long quantity;

    private BigDecimal amount;
}
