package com.campus.food.campusfood.vo;

import java.math.BigDecimal;

import lombok.Data;

/**
 * 管理端菜品分类销量。
 *
 * @author yang
 * @since 2026-12-18
 */
@Data
public class AdminStatsCategoryVO {

    private String categoryName;

    private Long quantity;

    private BigDecimal amount;
}
