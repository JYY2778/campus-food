package com.campus.food.campusfood.mapper;

import com.campus.food.campusfood.entity.StatDaily;
import com.campus.food.campusfood.vo.StatsOverviewVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

/**
 * 平台统计查询，跨 {@code sys_user} / {@code merchant} / {@code food_order} / {@code stat_daily}。
 *
 * @author yang
 * @since 2026-11-24
 */
@Mapper
public interface StatsMapper {

    /**
     * 平台总览：用户数、商家数、订单数、已支付实付总额。
     *
     * @return 总览数据，计数不为 null，金额无数据时为 0
     */
    StatsOverviewVO selectOverview();

    /**
     * 按日期范围查询平台日统计，按统计日升序。
     *
     * @param from 开始日期（含）
     * @param to   结束日期（含）
     * @return 日统计列表；无数据返回空列表
     */
    List<StatDaily> selectDaily(@Param("from") LocalDate from, @Param("to") LocalDate to);
}