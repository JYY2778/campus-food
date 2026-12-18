package com.campus.food.campusfood.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 店铺活动创建后，由 merchant-service 通知 user-service 给收藏/关注用户发站内信。
 *
 * @author yang
 * @since 2026-12-18
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class InboxCampaignDTO {

    /** 活动所属店铺 */
    private Long merchantId;

    /** 活动 ID */
    private Long campaignId;

    /** 活动标题 */
    private String campaignTitle;

    /** 店铺名称 */
    private String shopName;
}
