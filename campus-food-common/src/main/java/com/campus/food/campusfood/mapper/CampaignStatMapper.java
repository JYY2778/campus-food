package com.campus.food.campusfood.mapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.apache.ibatis.annotations.Param;

import com.campus.food.campusfood.entity.CampaignStat;

/**
 * 营销活动效果统计持久层，对应表 {@code campaign_stat}。
 *
 * @author yang
 * @since 2026-11-20
 */
public interface CampaignStatMapper {

    /**
     * 按活动 ID 集合汇总参与人数、订单数与销售额（跨统计日求和）。
     *
     * @param campaignIds 活动 ID 集合，不能为空
     * @return 每个活动一行，仅填 campaignId 与三项汇总值；无数据时为空列表
     */
    List<CampaignStat> selectTotalsByCampaignIds(@Param("campaignIds") List<Long> campaignIds);

    /**
     * 订单使用活动后累加当日统计；当日无记录时自动创建。
     *
     * @param campaignId         活动 ID
     * @param statDate           统计日
     * @param participantIncrement 参与人数增量（同一用户首次有效下单为 1，否则 0）
     * @param salesAmount        本单实付金额
     * @return 影响行数
     */
    int addOrderStat(@Param("campaignId") Long campaignId,
                     @Param("statDate") LocalDate statDate,
                     @Param("participantIncrement") int participantIncrement,
                     @Param("salesAmount") BigDecimal salesAmount);

    /**
     * 订单取消后扣减原统计日的订单数、销售额和必要的参与人数。
     *
     * @param campaignId         活动 ID
     * @param statDate           原订单统计日
     * @param participantDecrement 参与人数减量（该用户无其他有效活动订单时为 1，否则 0）
     * @param salesAmount        本单实付金额
     * @return 影响行数
     */
    int subtractOrderStat(@Param("campaignId") Long campaignId,
                          @Param("statDate") LocalDate statDate,
                          @Param("participantDecrement") int participantDecrement,
                          @Param("salesAmount") BigDecimal salesAmount);
}
