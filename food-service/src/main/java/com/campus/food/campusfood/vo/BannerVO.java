package com.campus.food.campusfood.vo;

import lombok.Data;

/**
 * 首页轮播展示对象。linkType 为 URL 时 linkId 为 null、linkUrl 有值。
 *
 * @author yang
 * @since 2026-11-20
 */
@Data
public class BannerVO {

    /**
     * 推荐位ID
     */
    private Long id;

    /**
     * 标题
     */
    private String title;

    /**
     * 展示图
     */
    private String imageUrl;

    /**
     * 跳转类型:FOOD/MERCHANT/URL/CAMPAIGN
     */
    private String linkType;

    /**
     * 跳转目标ID，URL 类型为 null
     */
    private Long linkId;

    /**
     * 外链，仅 URL 类型有值
     */
    private String linkUrl;

    /**
     * 排序号，升序展示
     */
    private Integer sortNo;

}