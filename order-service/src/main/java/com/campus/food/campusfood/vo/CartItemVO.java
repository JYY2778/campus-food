package com.campus.food.campusfood.vo;

import java.math.BigDecimal;

import lombok.Data;

/**
 * 购物车项（返回给前端，含可用状态）。
 *
 * @author yang
 * @since 2026-12-10
 */
@Data
public class CartItemVO {

    private Long foodId;

    private Long merchantId;

    private String shopName;

    private String campusArea;

    private String name;

    private BigDecimal price;

    private String coverUrl;

    private Integer stock;

    private Integer quantity;

    private Boolean available;

    /** 库存不足：购物车数量大于当前库存，需减少数量后才能结算 */
    private Boolean stockInsufficient;

    /** 不可购买原因，例如“已下架”“今日售罄” */
    private String unavailableReason;
}
