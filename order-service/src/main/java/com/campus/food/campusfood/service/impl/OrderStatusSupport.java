package com.campus.food.campusfood.service.impl;

import com.campus.food.campusfood.exception.BizException;
import org.springframework.util.StringUtils;

/**
 * 订单状态筛选参数校验，供用户订单与商家订单查询共用。
 */
public final class OrderStatusSupport {

    // 已支付、待接单
    public static final String PAID = "PAID";
    // 商家已接单
    public static final String ACCEPTED = "ACCEPTED";
    // 商家开始配送
    public static final String DELIVERING = "DELIVERING";
    // 已完成
    public static final String COMPLETED = "COMPLETED";
    // 已取消
    public static final String CANCELLED = "CANCELLED";

    private OrderStatusSupport() {
    }

    /**
     * 空值表示不过滤；只接受五种正式订单状态。
     */
    public static String normalizeStatus(String status) {
        if (!StringUtils.hasText(status)) {
            return null;
        }
        String st = status.trim();
        if (!PAID.equals(st) && !ACCEPTED.equals(st) && !DELIVERING.equals(st)
                && !COMPLETED.equals(st) && !CANCELLED.equals(st)) {
            throw new BizException("status 取值不合法");
        }
        return st;
    }
}
