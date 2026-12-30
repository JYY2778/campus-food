package com.campus.food.campusfood.mapper;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.campus.food.campusfood.vo.OrderCategoryStatVO;
import com.campus.food.campusfood.vo.OrderDailyStatVO;
import com.campus.food.campusfood.vo.OrderFoodStatVO;
import com.campus.food.campusfood.vo.OrderStatsSummaryVO;

/**
 * 商家订单统计查询，按店铺与时间范围聚合。
 *
 * @author yang
 * @since 2026-12-18
 */
@Mapper
public interface MerchantOrderStatsMapper {

    OrderStatsSummaryVO selectSummary(@Param("merchantIds") List<Long> merchantIds,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);

    Long countPending(@Param("merchantIds") List<Long> merchantIds);

    List<OrderDailyStatVO> selectDaily(@Param("merchantIds") List<Long> merchantIds,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);

    List<OrderCategoryStatVO> selectByCategory(@Param("merchantIds") List<Long> merchantIds,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);

    List<OrderFoodStatVO> selectTopFoods(@Param("merchantIds") List<Long> merchantIds,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end,
            @Param("limit") int limit);

    /** 区间内全部菜品的销售明细，不限条数 */
    List<OrderFoodStatVO> selectFoodStats(@Param("merchantIds") List<Long> merchantIds,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);
}
