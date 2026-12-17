package com.campus.food.campusfood.service.impl;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.campus.food.campusfood.common.UserContext;
import com.campus.food.campusfood.entity.FoodOrder;
import com.campus.food.campusfood.entity.Merchant;
import com.campus.food.campusfood.entity.OrderItem;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.mapper.CampaignStatMapper;
import com.campus.food.campusfood.mapper.FoodItemMapper;
import com.campus.food.campusfood.mapper.FoodOrderMapper;
import com.campus.food.campusfood.mapper.MerchantMapper;
import com.campus.food.campusfood.mapper.OrderItemMapper;
import com.campus.food.campusfood.mapper.PaymentRecordMapper;
import com.campus.food.campusfood.service.MerchantOrderService;
import com.campus.food.campusfood.util.PageUtils;
import com.campus.food.campusfood.vo.OrderSummaryVO;
import com.campus.food.campusfood.vo.PageVO;

/**
 * 商家侧订单处理：支持同一店主名下多家店铺；接单/取消/完成均为原子状态流转。
 */
@Service
public class MerchantOrderServiceImpl implements MerchantOrderService {

    private static final int ROLE_MERCHANT = 2;
    private static final int PAY_STATUS_REFUND = 3;
    private static final int MAX_REMARK_LEN = 255;
    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 50;

    private final FoodOrderMapper foodOrderMapper;
    private final OrderItemMapper orderItemMapper;
    private final FoodItemMapper foodItemMapper;
    private final PaymentRecordMapper paymentRecordMapper;
    private final MerchantMapper merchantMapper;
    private final CampaignStatMapper campaignStatMapper;
    private final OrderAssembler orderAssembler;

    @Autowired
    public MerchantOrderServiceImpl(FoodOrderMapper foodOrderMapper,
            OrderItemMapper orderItemMapper,
            FoodItemMapper foodItemMapper,
            PaymentRecordMapper paymentRecordMapper,
            MerchantMapper merchantMapper,
            CampaignStatMapper campaignStatMapper,
            OrderAssembler orderAssembler) {
        this.foodOrderMapper = foodOrderMapper;
        this.orderItemMapper = orderItemMapper;
        this.foodItemMapper = foodItemMapper;
        this.paymentRecordMapper = paymentRecordMapper;
        this.merchantMapper = merchantMapper;
        this.campaignStatMapper = campaignStatMapper;
        this.orderAssembler = orderAssembler;
    }

    @Override
    public PageVO<OrderSummaryVO> listMerchantOrders(String status, Integer page, Integer size) {
        List<Long> merchantIds = requireMerchantShopIds("只有商家可以查看订单");
        String st = OrderStatusSupport.normalizeStatus(status);
        int p = (page == null || page < 1) ? DEFAULT_PAGE : page;
        int s = (size == null || size < 1) ? DEFAULT_SIZE : Math.min(size, MAX_PAGE_SIZE);
        int total = foodOrderMapper.countByMerchantIds(merchantIds, st);
        List<FoodOrder> rows = foodOrderMapper.selectByMerchantIds(merchantIds, st, PageUtils.offset(p, s), s);
        List<OrderSummaryVO> list = new ArrayList<>();
        for (FoodOrder row : rows) {
            list.add(orderAssembler.toSummaryVo(row));
        }
        PageVO<OrderSummaryVO> pageVO = new PageVO<>();
        pageVO.setTotal(total);
        pageVO.setPage(p);
        pageVO.setSize(s);
        pageVO.setList(list);
        return pageVO;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void acceptOrder(Long orderId) {
        List<Long> merchantIds = requireMerchantShopIds("只有商家可以接单");
        if (orderId == null) {
            throw new BizException("orderId 不能为空");
        }
        FoodOrder order = foodOrderMapper.selectById(orderId);
        if (order == null) {
            throw new BizException("订单不存在");
        }
        assertMerchantOwnsOrder(merchantIds, order);
        if (!OrderStatusSupport.PAID.equals(order.getStatus())) {
            throw new BizException("只有待接单的已支付订单可以接单");
        }
        if (foodOrderMapper.acceptIfPaid(orderId, LocalDateTime.now()) != 1) {
            throw new BizException("只有待接单的已支付订单可以接单");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelOrder(Long orderId, String reason) {
        List<Long> merchantIds = requireMerchantShopIds("只有商家可以取消订单");
        if (orderId == null) {
            throw new BizException("orderId 不能为空");
        }
        String normalizedReason = blankToNull(reason);
        if (normalizedReason != null && normalizedReason.length() > MAX_REMARK_LEN) {
            throw new BizException("取消原因不能超过 255 字");
        }

        FoodOrder order = foodOrderMapper.selectById(orderId);
        if (order == null) {
            throw new BizException("订单不存在");
        }
        assertMerchantOwnsOrder(merchantIds, order);
        if (!OrderStatusSupport.PAID.equals(order.getStatus())) {
            throw new BizException("商家已接单或订单已结束，无法拒单");
        }

        // 带原状态条件的原子更新，避免并发取消重复回补库存。
        LocalDateTime cancelledAt = LocalDateTime.now();
        if (foodOrderMapper.cancelIfPaid(orderId, normalizedReason, cancelledAt) != 1) {
            throw new BizException("商家已接单或订单已结束，无法拒单");
        }

        List<OrderItem> items = orderItemMapper.selectByOrderId(orderId);
        for (OrderItem item : items) {
            foodItemMapper.restoreStock(item.getFoodId(), item.getQuantity());
        }
        paymentRecordMapper.updateStatusByOrderId(orderId, PAY_STATUS_REFUND);

        // 取消后同步扣减原订单所属活动的效果统计。
        if (order.getCampaignId() != null) {
            int remainingActive = foodOrderMapper.countActiveCampaignOrders(order.getCampaignId(), order.getUserId());
            LocalDateTime orderTime = order.getCreatedAt() != null ? order.getCreatedAt() : cancelledAt;
            campaignStatMapper.subtractOrderStat(order.getCampaignId(), orderTime.toLocalDate(),
                    remainingActive == 0 ? 1 : 0, order.getPayAmount());
        }
    }

    @Override
    public void completeOrder(Long orderId) {
        List<Long> merchantIds = requireMerchantShopIds("只有商家可以完成订单");
        if (orderId == null) {
            throw new BizException("orderId 不能为空");
        }

        FoodOrder order = foodOrderMapper.selectById(orderId);
        if (order == null) {
            throw new BizException("订单不存在");
        }
        assertMerchantOwnsOrder(merchantIds, order);
        if (!OrderStatusSupport.ACCEPTED.equals(order.getStatus())) {
            throw new BizException("只有已接单的订单可以完成");
        }

        if (foodOrderMapper.completeIfAccepted(orderId, LocalDateTime.now()) != 1) {
            throw new BizException("只有已接单的订单可以完成");
        }
    }

    private List<Long> requireMerchantShopIds(String message) {
        Long curId = UserContext.getUserId();
        if (curId == null) {
            throw new BizException("请先登录");
        }
        if (UserContext.getRoleId() == null || UserContext.getRoleId() != ROLE_MERCHANT) {
            throw new BizException(message);
        }
        List<Merchant> shops = merchantMapper.selectByOwnerUserId(curId);
        if (shops == null || shops.isEmpty()) {
            throw new BizException("尚未入驻店铺");
        }
        List<Long> ids = new ArrayList<>();
        for (Merchant shop : shops) {
            if (shop.getId() != null) {
                ids.add(shop.getId());
            }
        }
        if (ids.isEmpty()) {
            throw new BizException("尚未入驻店铺");
        }
        return ids;
    }

    /** 当前登录商家是否拥有该订单所属店铺（支持同一店主名下多家店铺）。 */
    private void assertMerchantOwnsOrder(List<Long> merchantIds, FoodOrder order) {
        if (merchantIds == null || order.getMerchantId() == null || !merchantIds.contains(order.getMerchantId())) {
            throw new BizException("该订单不属于你的店铺");
        }
    }

    private static String blankToNull(String s) {
        return StringUtils.hasText(s) ? s.trim() : null;
    }
}
