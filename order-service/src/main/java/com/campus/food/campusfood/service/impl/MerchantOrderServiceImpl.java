package com.campus.food.campusfood.service.impl;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.campus.food.campusfood.common.UserContext;
import com.campus.food.campusfood.dto.InboxCreateDTO;
import com.campus.food.campusfood.entity.FoodOrder;
import com.campus.food.campusfood.entity.Merchant;
import com.campus.food.campusfood.entity.OrderItem;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.feign.UserFeignClient;
import com.campus.food.campusfood.mapper.CampaignStatMapper;
import com.campus.food.campusfood.mapper.FoodItemMapper;
import com.campus.food.campusfood.mapper.FoodOrderMapper;
import com.campus.food.campusfood.mapper.MerchantMapper;
import com.campus.food.campusfood.mapper.MerchantOrderStatsMapper;
import com.campus.food.campusfood.mapper.OrderItemMapper;
import com.campus.food.campusfood.mapper.PaymentRecordMapper;
import com.campus.food.campusfood.service.MerchantOrderService;
import com.campus.food.campusfood.util.PageUtils;
import com.campus.food.campusfood.vo.MerchantOrderStatsVO;
import com.campus.food.campusfood.vo.OrderCategoryStatVO;
import com.campus.food.campusfood.vo.OrderDailyStatVO;
import com.campus.food.campusfood.vo.OrderFoodStatVO;
import com.campus.food.campusfood.vo.OrderStatsSummaryVO;
import com.campus.food.campusfood.vo.OrderSummaryVO;
import com.campus.food.campusfood.vo.PageVO;

/**
 * 商家侧订单处理：支持同一店主名下多家店铺；接单/取消/完成均为原子状态流转。
 */
@Service
public class MerchantOrderServiceImpl implements MerchantOrderService {

    private static final Logger log = LoggerFactory.getLogger(MerchantOrderServiceImpl.class);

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
    private final UserFeignClient userFeignClient;
    private final MerchantOrderStatsMapper merchantOrderStatsMapper;

    @Autowired
    public MerchantOrderServiceImpl(FoodOrderMapper foodOrderMapper,
            OrderItemMapper orderItemMapper,
            FoodItemMapper foodItemMapper,
            PaymentRecordMapper paymentRecordMapper,
            MerchantMapper merchantMapper,
            CampaignStatMapper campaignStatMapper,
            OrderAssembler orderAssembler,
            UserFeignClient userFeignClient,
            MerchantOrderStatsMapper merchantOrderStatsMapper) {
        this.foodOrderMapper = foodOrderMapper;
        this.orderItemMapper = orderItemMapper;
        this.foodItemMapper = foodItemMapper;
        this.paymentRecordMapper = paymentRecordMapper;
        this.merchantMapper = merchantMapper;
        this.campaignStatMapper = campaignStatMapper;
        this.orderAssembler = orderAssembler;
        this.userFeignClient = userFeignClient;
        this.merchantOrderStatsMapper = merchantOrderStatsMapper;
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

    /**
     * {@inheritDoc}
     *
     * <p>
     * 默认统计最近 7 天（含今天），只统计已支付、已接单、已完成的订单；
     * 每日趋势补齐区间内没有订单的日期，方便前端画连续折线。
     */
    @Override
    public MerchantOrderStatsVO getMerchantOrderStats(String from, String to) {
        List<Long> merchantIds = requireMerchantShopIds("只有商家可以查看订单统计");
        LocalDate toDate = parseStatDate(to, LocalDate.now());
        LocalDate fromDate = parseStatDate(from, toDate.minusDays(6));
        if (fromDate.isAfter(toDate)) {
            throw new BizException("开始日期不能晚于结束日期");
        }
        if (java.time.temporal.ChronoUnit.DAYS.between(fromDate, toDate) > 365) {
            throw new BizException("统计跨度不能超过 366 天");
        }
        LocalDateTime start = fromDate.atStartOfDay();
        LocalDateTime end = toDate.plusDays(1).atStartOfDay();

        OrderStatsSummaryVO summary = merchantOrderStatsMapper.selectSummary(merchantIds, start, end);
        MerchantOrderStatsVO vo = new MerchantOrderStatsVO();
        vo.setFrom(fromDate.toString());
        vo.setTo(toDate.toString());
        vo.setOrderCount(summary == null || summary.getOrderCount() == null ? 0L : summary.getOrderCount());
        vo.setPayAmount(summary == null || summary.getPayAmount() == null
                ? BigDecimal.ZERO : summary.getPayAmount());
        Long pending = merchantOrderStatsMapper.countPending(merchantIds);
        vo.setPendingCount(pending == null ? 0L : pending);

        Map<String, OrderDailyStatVO> byDate = new LinkedHashMap<>();
        for (OrderDailyStatVO row : merchantOrderStatsMapper.selectDaily(merchantIds, start, end)) {
            if (row.getStatDate() != null) {
                byDate.put(row.getStatDate(), row);
            }
        }
        List<OrderDailyStatVO> daily = new ArrayList<>();
        for (LocalDate d = fromDate; !d.isAfter(toDate); d = d.plusDays(1)) {
            OrderDailyStatVO row = byDate.get(d.toString());
            if (row == null) {
                row = new OrderDailyStatVO();
                row.setStatDate(d.toString());
                row.setOrderCount(0L);
                row.setPayAmount(BigDecimal.ZERO);
            }
            daily.add(row);
        }
        vo.setDaily(daily);

        List<OrderCategoryStatVO> categories = merchantOrderStatsMapper.selectByCategory(merchantIds, start, end);
        vo.setCategories(categories == null ? List.of() : categories);
        List<OrderFoodStatVO> topFoods = merchantOrderStatsMapper.selectTopFoods(merchantIds, start, end, 8);
        vo.setTopFoods(topFoods == null ? List.of() : topFoods);
        List<OrderFoodStatVO> foods = merchantOrderStatsMapper.selectFoodStats(merchantIds, start, end);
        vo.setFoods(foods == null ? List.of() : foods);
        return vo;
    }

    private LocalDate parseStatDate(String value, LocalDate fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw new BizException("日期格式应为 yyyy-MM-dd");
        }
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
        // 带原状态的条件更新：只有 PAID 能改为 ACCEPTED，防止重复接单。
        if (foodOrderMapper.acceptIfPaid(orderId, LocalDateTime.now()) != 1) {
            throw new BizException("只有待接单的已支付订单可以接单");
        }
        notifyOrderStatus(order, "订单已接单", "你的订单 " + order.getOrderNo() + " 已被商家接单，正在准备中。");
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

        // 取消成功：回补库存并将销量扣回（最多扣到 0）。
        List<OrderItem> items = orderItemMapper.selectByOrderId(orderId);
        for (OrderItem item : items) {
            foodItemMapper.restoreStock(item.getFoodId(), item.getQuantity());
        }
        // 支付记录状态改为退款。
        paymentRecordMapper.updateStatusByOrderId(orderId, PAY_STATUS_REFUND);

        // 取消后同步扣减原订单所属活动的效果统计。
        if (order.getCampaignId() != null) {
            int remainingActive = foodOrderMapper.countActiveCampaignOrders(order.getCampaignId(), order.getUserId());
            LocalDateTime orderTime = order.getCreatedAt() != null ? order.getCreatedAt() : cancelledAt;
            campaignStatMapper.subtractOrderStat(order.getCampaignId(), orderTime.toLocalDate(),
                    remainingActive == 0 ? 1 : 0, order.getPayAmount());
        }
        notifyOrderStatus(order, "订单已被取消", "很抱歉，你的订单 " + order.getOrderNo() + " 已被商家取消。");
    }

    @Override
    public void deliverOrder(Long orderId) {
        List<Long> merchantIds = requireMerchantShopIds("只有商家可以开始配送");
        if (orderId == null) {
            throw new BizException("orderId 不能为空");
        }

        FoodOrder order = foodOrderMapper.selectById(orderId);
        if (order == null) {
            throw new BizException("订单不存在");
        }
        assertMerchantOwnsOrder(merchantIds, order);
        if (!OrderStatusSupport.ACCEPTED.equals(order.getStatus())) {
            throw new BizException("只有已接单的订单可以开始配送");
        }

        // 条件更新：只有 ACCEPTED 能变为 DELIVERING，防止重复开始配送。
        if (foodOrderMapper.deliverIfAccepted(orderId) != 1) {
            throw new BizException("只有已接单的订单可以开始配送");
        }
        notifyOrderStatus(order, "订单配送中", "你的订单 " + order.getOrderNo() + " 已开始配送，请保持手机畅通。");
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
        if (!OrderStatusSupport.DELIVERING.equals(order.getStatus())) {
            throw new BizException("只有配送中的订单可以完成");
        }

        // 条件更新：只有 DELIVERING 能变为 COMPLETED，防止重复完成。
        if (foodOrderMapper.completeIfDelivering(orderId, LocalDateTime.now()) != 1) {
            throw new BizException("只有配送中的订单可以完成");
        }
        notifyOrderStatus(order, "订单已完成", "你的订单 " + order.getOrderNo() + " 已完成，祝你用餐愉快。");
    }

    /**
     * 给下单用户发订单状态站内信；通知失败不影响订单状态变更。
     *
     * @param order   订单
     * @param title   标题
     * @param content 正文
     */
    private void notifyOrderStatus(FoodOrder order, String title, String content) {
        try {
            userFeignClient.createInbox(new InboxCreateDTO(
                    order.getUserId(), "ORDER", title, content, "ORDER", order.getId()));
        } catch (Exception e) {
            log.warn("订单站内信发送失败, orderId={}", order.getId(), e);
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
