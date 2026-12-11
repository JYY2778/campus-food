package com.campus.food.campusfood.vo;

import java.math.BigDecimal;

import lombok.Data;

/**
 * 购物车行（Mapper 查询结果，含菜品与店铺实时状态）。
 *
 * @author yang
 * @since 2026-12-10
 */
@Data
public class CartItemRowVO {

    private Long foodId;

    private Long merchantId;

    private String shopName;

    private String campusArea;

    private String name;

    private BigDecimal price;

    private String coverUrl;

    private Integer stock;

    private Integer foodStatus;

    private Integer foodDeleted;

    private Integer merchantAuditStatus;

    private Integer merchantStatus;

    private Integer merchantDeleted;

    private Integer quantity;
}