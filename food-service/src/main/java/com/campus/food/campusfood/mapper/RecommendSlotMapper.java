package com.campus.food.campusfood.mapper;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.campus.food.campusfood.entity.RecommendSlot;

/**
 * {@code recommend_slot} 表 MyBatis Mapper。
 *
 * @author yang
 * @since 2026-11-20
 */
@Mapper
public interface RecommendSlotMapper {

    /**
     * 查询指定位置启用中且处于生效时间窗内的推荐位，按排序号、ID 升序，最多 20 条。
     * 起止时间为 null 表示该侧不设限。
     *
     * @param slotCode 位置编码，如 HOME_BANNER
     * @param now      当前时间
     * @return 推荐位列表；无数据返回空列表
     */
    List<RecommendSlot> selectActiveBySlotCode(@Param("slotCode") String slotCode,
                                               @Param("now") LocalDateTime now);
}