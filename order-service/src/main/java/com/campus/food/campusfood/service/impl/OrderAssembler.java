package com.campus.food.campusfood.service.impl;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.campus.food.campusfood.entity.FoodOrder;
import com.campus.food.campusfood.entity.Merchant;
import com.campus.food.campusfood.entity.OrderItem;
import com.campus.food.campusfood.mapper.MerchantMapper;
import com.campus.food.campusfood.mapper.OrderItemMapper;
import com.campus.food.campusfood.vo.OrderDetailVO;
import com.campus.food.campusfood.vo.OrderItemLineVO;
import com.campus.food.campusfood.vo.OrderSummaryVO;

/**
 * 订单实体到视图对象的转换，隔离查询接口与 VO 组装细节。
 */
@Component
public class OrderAssembler {

    private final MerchantMapper merchantMapper;
    private final OrderItemMapper orderItemMapper;

    public OrderAssembler(MerchantMapper merchantMapper, OrderItemMapper orderItemMapper) {
        this.merchantMapper = merchantMapper;
        this.orderItemMapper = orderItemMapper;
    }

    public String loadShopName(Long merchantId) {
        Merchant m = merchantMapper.selectById(merchantId);
        return m == null ? "店铺" : m.getShopName();
    }

    public OrderSummaryVO toSummaryVo(FoodOrder row) {
        return toSummaryVo(row, loadShopName(row.getMerchantId()));
    }

    public OrderSummaryVO toSummaryVo(FoodOrder row, String shopName) {
        OrderSummaryVO vo = new OrderSummaryVO();
        vo.setOrderId(row.getId());
        vo.setOrderNo(row.getOrderNo());
        vo.setMerchantId(row.getMerchantId());
        vo.setShopName(shopName);
        vo.setPayAmount(row.getPayAmount());
        vo.setDeliveryType(row.getDeliveryType());
        vo.setStatus(row.getStatus());
        vo.setCreatedAt(row.getCreatedAt());
        return vo;
    }

    public OrderDetailVO toDetailVo(FoodOrder order) {
        OrderDetailVO vo = new OrderDetailVO();
        vo.setOrderId(order.getId());
        vo.setOrderNo(order.getOrderNo());
        vo.setMerchantId(order.getMerchantId());
        vo.setShopName(loadShopName(order.getMerchantId()));
        vo.setTotalAmount(order.getTotalAmount());
        vo.setPayAmount(order.getPayAmount());
        vo.setDeliveryType(order.getDeliveryType());
        vo.setDeliveryAddress(order.getDeliveryAddress());
        vo.setRemark(order.getRemark());
        vo.setStatus(order.getStatus());
        vo.setCancelReason(order.getCancelReason());
        vo.setPaidAt(order.getPaidAt());
        vo.setAcceptedAt(order.getAcceptedAt());
        vo.setCompletedAt(order.getCompletedAt());
        vo.setCancelledAt(order.getCancelledAt());
        vo.setCreatedAt(order.getCreatedAt());
        List<OrderItemLineVO> lines = new ArrayList<>();
        for (OrderItem row : orderItemMapper.selectByOrderId(order.getId())) {
            OrderItemLineVO line = new OrderItemLineVO();
            line.setFoodId(row.getFoodId());
            line.setFoodName(row.getFoodName());
            line.setUnitPrice(row.getUnitPrice());
            line.setQuantity(row.getQuantity());
            line.setAmount(row.getAmount());
            lines.add(line);
        }
        vo.setItems(lines);
        return vo;
    }
}
