package com.campus.food.campusfood.dto;

import lombok.Data;

/**
 * 修改购物车数量请求。
 *
 * @author yang
 * @since 2026-12-10
 */
@Data
public class UpdateCartQuantityDTO {

    /** 目标数量，1–99 */
    private Integer quantity;
}