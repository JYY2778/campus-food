package com.campus.food.campusfood.service;

import com.campus.food.campusfood.vo.OrderSummaryVO;
import com.campus.food.campusfood.vo.PageVO;

/**
 * 商家订单处理：查看本店订单、接单、拒单/取消、完成。
 */
public interface MerchantOrderService {

    PageVO<OrderSummaryVO> listMerchantOrders(String status, Integer page, Integer size);

    void acceptOrder(Long orderId);

    void cancelOrder(Long orderId, String reason);

    void completeOrder(Long orderId);
}
