package com.campus.food.campusfood.mapper;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.campus.food.campusfood.vo.AdminStatsCategoryVO;
import com.campus.food.campusfood.vo.AdminStatsMerchantRankVO;
import com.campus.food.campusfood.vo.AdminStatsRetentionVO;
import com.campus.food.campusfood.vo.AdminStatsTrendVO;

/**
 * 管理端运营统计查询，直接聚合用户、登录、订单与菜品表。
 *
 * @author yang
 * @since 2026-12-18
 */
@Mapper
public interface AdminStatsMapper {

    List<AdminStatsTrendVO> selectNewUserTrend(@Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);

    List<AdminStatsTrendVO> selectActiveUserTrend(@Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);

    List<AdminStatsTrendVO> selectOrderTrend(@Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);

    long countActiveUsers(@Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);

    AdminStatsRetentionVO selectRetention(@Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);

    List<AdminStatsMerchantRankVO> selectMerchantRanking(@Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end,
            @Param("limit") int limit);

    List<AdminStatsCategoryVO> selectCategorySales(@Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);
}
