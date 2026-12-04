package com.campus.food.campusfood.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 平台日统计，对应表 {@code stat_daily}。
 *
 * @author yang
 * @since 2026-11-24
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StatDaily {

    /**
     * 主键
     */
    private Long id;

    /**
     * 统计日
     */
    private LocalDate statDate;

    /**
     * 累计用户
     */
    private Integer userTotal;

    /**
     * 新增用户
     */
    private Integer userNew;

    /**
     * 日活
     */
    private Integer dau;

    /**
     * 订单数
     */
    private Integer orderCnt;

    /**
     * 成交额
     */
    private BigDecimal gmv;

    /**
     * 评价数
     */
    private Integer reviewCnt;

    /**
     * 活跃商家数
     */
    private Integer merchantActive;

    /**
     * 写入时间
     */
    private LocalDateTime createdAt;

}