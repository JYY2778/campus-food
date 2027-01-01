package com.campus.food.campusfood.service;

import com.campus.food.campusfood.vo.MerchantOrderStatsVO;
import com.campus.food.campusfood.vo.OrderSummaryVO;
import com.campus.food.campusfood.vo.PageVO;

/**
 * 商家订单处理：查看本店订单、接单、拒单/取消、完成。
 */
public interface MerchantOrderService {

    PageVO<OrderSummaryVO> listMerchantOrders(String status, Integer page, Integer size);

    /**
     * 当前商家的订单统计：汇总、每日趋势、分类销量与热销菜品。
     *
     * @param from 开始日期 yyyy-MM-dd，空默认 7 天前
     * @param to   结束日期 yyyy-MM-dd，空默认今天
     * @return 统计结果
     */
    MerchantOrderStatsVO getMerchantOrderStats(String from, String to);

    void acceptOrder(Long orderId);

    void cancelOrder(Long orderId, String reason);

    void deliverOrder(Long orderId);

    void completeOrder(Long orderId);
}
