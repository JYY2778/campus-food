package com.campus.food.campusfood.service.impl;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.campus.food.campusfood.entity.FoodOrder;
import com.campus.food.campusfood.entity.FullReductionRule;
import com.campus.food.campusfood.entity.MarketingCampaign;
import com.campus.food.campusfood.entity.PercentageDiscountRule;
import com.campus.food.campusfood.mapper.MarketingCampaignMapper;

/**
 * 订单优惠计算：在有效活动中选择减免金额最大的一项，并把结果写回订单。
 */
@Component
public class OrderPromotionCalculator {

    private static final Logger log = LoggerFactory.getLogger(OrderPromotionCalculator.class);

    private final MarketingCampaignMapper campaignMapper;

    public OrderPromotionCalculator(MarketingCampaignMapper campaignMapper) {
        this.campaignMapper = campaignMapper;
    }

    /**
     * 对订单应用当前最优折扣或满减；无效规则只记日志并跳过。
     */
    public void applyBestPromotion(FoodOrder order, LocalDateTime now) {
        BigDecimal total = order.getTotalAmount();
        BigDecimal best = BigDecimal.ZERO;
        for (MarketingCampaign campaign : campaignMapper.selectActiveOrderPromotions(order.getMerchantId(), now)) {
            try {
                BigDecimal saving = switch (campaign.getCampaignType()) {
                    case "DISCOUNT" -> PercentageDiscountRule.parse(campaign.getRuleJson()).discountFor(total);
                    case "FULL_REDUCE" -> FullReductionRule.parse(campaign.getRuleJson()).discountFor(total);
                    default -> BigDecimal.ZERO;
                };
                if (saving.compareTo(best) > 0) {
                    best = saving;
                    order.setCampaignId(campaign.getId());
                }
            } catch (IllegalArgumentException e) {
                log.warn("跳过无效优惠规则，活动 ID {}", campaign.getId());
            }
        }
        order.setDiscountAmount(best);
        order.setPayAmount(total.subtract(best));
    }
}
