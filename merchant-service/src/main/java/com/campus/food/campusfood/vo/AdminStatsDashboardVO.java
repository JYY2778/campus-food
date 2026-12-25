package com.campus.food.campusfood.vo;

import java.math.BigDecimal;
import java.util.List;

import com.campus.food.campusfood.vo.StatsOverviewVO;

import lombok.Data;

/**
 * 管理端数据统计看板：总览、区间指标、趋势、排行与分类销量。
 *
 * @author yang
 * @since 2026-12-18
 */
@Data
public class AdminStatsDashboardVO {

    private String from;

    private String to;

    /** 全站累计总览 */
    private StatsOverviewVO overview;

    /** 区间内新注册用户数 */
    private Long newUsers;

    /** 区间内有成功登录的用户数 */
    private Long activeUsers;

    /** 区间内新用户 7 日留存人群数与留存人数 */
    private Long cohortCount;

    private Long retainedCount;

    /** 留存率 0~1 */
    private Double retentionRate;

    /** 区间内有效订单数 */
    private Long rangeOrderCount;

    /** 区间内有效订单实付金额 */
    private BigDecimal rangePayAmount;

    private List<AdminStatsTrendVO> trend;

    private List<AdminStatsMerchantRankVO> merchantRanking;

    private List<AdminStatsCategoryVO> categorySales;
}
