package com.campus.food.campusfood.dto;

import lombok.Data;

/**
 * 加入购物车请求。
 *
 * @author yang
 * @since 2026-12-10
 */
@Data
public class AddCartItemDTO {

    /** 菜品 ID */
    private Long foodId;

    /** 数量，不传按 1 处理 */
    private Integer quantity;
}