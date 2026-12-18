package com.campus.food.campusfood.vo;

import java.math.BigDecimal;

import lombok.Data;

/**
 * 管理端商家经营排行。
 *
 * @author yang
 * @since 2026-12-18
 */
@Data
public class AdminStatsMerchantRankVO {

    private Long merchantId;

    private String shopName;

    private Long orderCount;

    private BigDecimal payAmount;
}
