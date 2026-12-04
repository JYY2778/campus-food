package com.campus.food.campusfood.entity;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 首页/活动推荐位，对应表 {@code recommend_slot}。
 *
 * @author yang
 * @since 2026-11-20
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecommendSlot {

    /**
     * 推荐位ID
     */
    private Long id;

    /**
     * 位置编码(HOME_BANNER等)
     */
    private String slotCode;

    /**
     * 标题
     */
    private String title;

    /**
     * 目标类型:FOOD/MERCHANT/URL/CAMPAIGN
     */
    private String targetType;

    /**
     * 目标ID
     */
    private Long targetId;

    /**
     * 外链
     */
    private String linkUrl;

    /**
     * 展示图
     */
    private String imageUrl;

    /**
     * 排序
     */
    private Integer sortNo;

    /**
     * 状态:1启用0停用
     */
    private Integer status;

    /**
     * 生效开始
     */
    private LocalDateTime startAt;

    /**
     * 生效结束
     */
    private LocalDateTime endAt;

    /**
     * 创建时间
     */
    private LocalDateTime createdAt;

}