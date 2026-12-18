package com.campus.food.campusfood.service.impl;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.campus.food.campusfood.common.UserContext;
import com.campus.food.campusfood.dto.InboxCreateDTO;
import com.campus.food.campusfood.dto.OrderLineDTO;
import com.campus.food.campusfood.dto.PlaceOrderDTO;
import com.campus.food.campusfood.entity.FullReductionRule;
import com.campus.food.campusfood.entity.PercentageDiscountRule;
import com.campus.food.campusfood.entity.MarketingCampaign;
import com.campus.food.campusfood.mapper.MarketingCampaignMapper;
import com.campus.food.campusfood.entity.FoodItem;
import com.campus.food.campusfood.entity.FoodOrder;
import com.campus.food.campusfood.entity.Merchant;
import com.campus.food.campusfood.entity.OrderItem;
import com.campus.food.campusfood.entity.PaymentRecord;
import com.campus.food.campusfood.enums.FoodItemStatus;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.feign.UserFeignClient;
import com.campus.food.campusfood.mapper.FoodItemMapper;
import com.campus.food.campusfood.mapper.FoodOrderMapper;
import com.campus.food.campusfood.mapper.MerchantMapper;
import com.campus.food.campusfood.mapper.MerchantOrderStatsMapper;
import com.campus.food.campusfood.mapper.OrderItemMapper;
import com.campus.food.campusfood.mapper.PaymentRecordMapper;
import com.campus.food.campusfood.service.OrderService;
import com.campus.food.campusfood.vo.MerchantOrderStatsVO;
import com.campus.food.campusfood.vo.OrderCategoryStatVO;
import com.campus.food.campusfood.vo.OrderDailyStatVO;
import com.campus.food.campusfood.vo.OrderDetailVO;
import com.campus.food.campusfood.vo.OrderFoodStatVO;
import com.campus.food.campusfood.vo.OrderItemLineVO;
import com.campus.food.campusfood.vo.OrderPlaceVO;
import com.campus.food.campusfood.vo.OrderStatsSummaryVO;
import com.campus.food.campusfood.vo.OrderSummaryVO;
import com.campus.food.campusfood.vo.PageVO;

/**
 * 订单业务：下单支付、用户查状态。
 *
 * @author yang
 * @since 2026-11-05
 */
@Service
public class OrderServiceImpl implements OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderServiceImpl.class);

    private static final int ROLE_USER = 1;
    private static final int ROLE_MERCHANT = 2;

    private static final int MERCHANT_AUDIT_PASS = 1;
    private static final int MERCHANT_OPEN = 1;

    private static final String STATUS_PAID = "PAID";
    private static final String STATUS_ACCEPTED = "ACCEPTED";
    private static final String STATUS_COMPLETED = "COMPLETED";
    private static final String STATUS_CANCELLED = "CANCELLED";
    private static final String PAY_WECHAT = "WECHAT";
    private static final String PAY_MOCK = "MOCK";
    private static final int PAY_STATUS_SUCCESS = 1;

    private static final int DELIVERY_PICKUP = 1;
    private static final int DELIVERY_TO_DORM = 2;

    private static final int MAX_QTY = 99;
    private static final int MAX_REMARK_LEN = 255;
    private static final int MAX_ADDRESS_LEN = 255;

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 50;

    private static final String IDEM_KEY_PREFIX = "order:idem:";

    private final MarketingCampaignMapper campaignMapper;
    private final FoodOrderMapper foodOrderMapper;
    private final OrderItemMapper orderItemMapper;
    private final PaymentRecordMapper paymentRecordMapper;
    private final FoodItemMapper foodItemMapper;
    private final MerchantMapper merchantMapper;
    private final UserFeignClient userFeignClient;
    private final StringRedisTemplate stringRedisTemplate;

    @Autowired
    private MerchantOrderStatsMapper merchantOrderStatsMapper;

    /**
     * @param foodOrderMapper     订单主表
     * @param orderItemMapper     明细
     * @param paymentRecordMapper 支付记录
     * @param foodItemMapper      菜品（扣库存）
     * @param merchantMapper      店铺营业状态
     * @param userFeignClient     订单状态站内信
     * @param stringRedisTemplate 幂等令牌
     */
    @Autowired
    public OrderServiceImpl(FoodOrderMapper foodOrderMapper,
            OrderItemMapper orderItemMapper,
            PaymentRecordMapper paymentRecordMapper,
            FoodItemMapper foodItemMapper,
            MerchantMapper merchantMapper,
            MarketingCampaignMapper campaignMapper,
            UserFeignClient userFeignClient,
            StringRedisTemplate stringRedisTemplate) {
        this.campaignMapper = campaignMapper;
        this.foodOrderMapper = foodOrderMapper;
        this.orderItemMapper = orderItemMapper;
        this.paymentRecordMapper = paymentRecordMapper;
        this.foodItemMapper = foodItemMapper;
        this.merchantMapper = merchantMapper;
        this.userFeignClient = userFeignClient;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /**
     * {@inheritDoc}
     *
     * <p>
     * 校验菜品与店铺后扣库存，写主表/明细/支付记录，MOCK 直接 {@code PAID}。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public OrderPlaceVO placeOrder(PlaceOrderDTO dto) {
        Long userId = requireStudentUser("只有学生可以下单");
        validatePlaceOrder(dto);

        Map<Long, Integer> merged = mergeLines(dto.getItems());
        List<ResolvedLine> lines = resolveLines(merged);
        Long merchantId = lines.get(0).food.getMerchantId();
        for (ResolvedLine line : lines) {
            if (!merchantId.equals(line.food.getMerchantId())) {
                throw new BizException("请分开结算不同店铺的菜品");
            }
        }

        Merchant merchant = merchantMapper.selectById(merchantId);
        if (merchant == null || (merchant.getDeleted() != null && merchant.getDeleted() != 0)) {
            throw new BizException("店铺不存在");
        }
        if (merchant.getAuditStatus() == null || merchant.getAuditStatus() != MERCHANT_AUDIT_PASS) {
            throw new BizException("店铺尚未通过审核，无法下单");
        }
        if (merchant.getStatus() == null || merchant.getStatus() != MERCHANT_OPEN) {
            throw new BizException("店铺休息中，暂不可下单");
        }

        assertIdempotent(userId, dto.getClientOrderToken());

        BigDecimal total = BigDecimal.ZERO;
        for (ResolvedLine line : lines) {
            if (foodItemMapper.tryDecrementStock(line.food.getId(), line.quantity) != 1) {
                throw new BizException("「" + line.food.getName() + "」库存不足，下单失败");
            }
            total = total.add(line.amount);
        }

        LocalDateTime now = LocalDateTime.now();
        String orderNo = buildOrderNo(userId);

        FoodOrder order = new FoodOrder();
        order.setOrderNo(orderNo);
        order.setUserId(userId);
        order.setMerchantId(merchantId);
        order.setTotalAmount(total);
        applyBestPromotion(order, now);
        order.setStatus(STATUS_PAID);
        order.setDeliveryType(dto.getDeliveryType());
        order.setDeliveryAddress(blankToNull(dto.getDeliveryAddress()));
        order.setRemark(blankToNull(dto.getRemark()));
        order.setPaidAt(now);
        foodOrderMapper.insert(order);

        for (ResolvedLine line : lines) {
            OrderItem item = new OrderItem();
            item.setOrderId(order.getId());
            item.setFoodId(line.food.getId());
            item.setFoodName(line.food.getName());
            item.setUnitPrice(line.food.getPrice());
            item.setQuantity(line.quantity);
            item.setAmount(line.amount);
            orderItemMapper.insert(item);
        }

        String payChannel = resolvePayChannel(dto.getPayChannel());
        PaymentRecord pay = new PaymentRecord();
        pay.setOrderId(order.getId());
        pay.setOrderNo(orderNo);
        pay.setPayChannel(payChannel);
        pay.setTradeNo(payChannel + "-" + orderNo);
        pay.setAmount(order.getPayAmount());
        pay.setStatus(PAY_STATUS_SUCCESS);
        pay.setPaidAt(now);
        paymentRecordMapper.insert(pay);

        OrderPlaceVO vo = new OrderPlaceVO();
        vo.setOrderId(order.getId());
        vo.setOrderNo(orderNo);
        vo.setStatus(STATUS_PAID);
        vo.setPayAmount(order.getPayAmount());
        return vo;
    }

    private void applyBestPromotion(FoodOrder order, LocalDateTime now) {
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

    /**
     * {@inheritDoc}
     *
     * <p>
     * 只查当前学生自己的单，可按状态筛。
     */
    @Override
    public PageVO<OrderSummaryVO> listMyOrders(String status, Integer page, Integer size) {
        Long userId = requireStudentUser("只有学生可以查看自己的订单");
        String st = normalizeStatus(status);
        int p = (page == null || page < 1) ? DEFAULT_PAGE : page;
        int s = (size == null || size < 1) ? DEFAULT_SIZE : Math.min(size, MAX_PAGE_SIZE);
        int total = foodOrderMapper.countByUserId(userId, st);
        List<FoodOrder> rows = foodOrderMapper.selectByUserId(userId, st, (p - 1) * s, s);
        List<OrderSummaryVO> list = new ArrayList<>();
        for (FoodOrder row : rows) {
            list.add(toSummaryVo(row, loadShopName(row.getMerchantId())));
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
     * 不是本人的订单当无权查看。
     */
    @Override
    public OrderDetailVO getMyOrderDetail(Long orderId) {
        Long userId = requireStudentUser("只有学生可以查看自己的订单");
        if (orderId == null) {
            throw new BizException("orderId 不能为空");
        }
        FoodOrder order = foodOrderMapper.selectById(orderId);
        if (order == null) {
            throw new BizException("订单不存在");
        }
        if (!userId.equals(order.getUserId())) {
            throw new BizException("无权查看该订单");
        }
        return toDetailVo(order);
    }

    private void validatePlaceOrder(PlaceOrderDTO dto) {
        if (dto == null || dto.getItems() == null || dto.getItems().isEmpty()) {
            throw new BizException("请至少选择一件商品");
        }
        if (dto.getDeliveryType() == null
                || (dto.getDeliveryType() != DELIVERY_PICKUP && dto.getDeliveryType() != DELIVERY_TO_DORM)) {
            throw new BizException("deliveryType 取值不合法");
        }
        if (dto.getDeliveryType() == DELIVERY_TO_DORM) {
            if (!StringUtils.hasText(dto.getDeliveryAddress())
                    || dto.getDeliveryAddress().length() > MAX_ADDRESS_LEN) {
                throw new BizException("配送到寝必须填写收货地址");
            }
        }
        if (dto.getRemark() != null && dto.getRemark().length() > MAX_REMARK_LEN) {
            throw new BizException("备注不能超过 255 字");
        }
        if (!StringUtils.hasText(dto.getClientOrderToken())) {
            throw new BizException("缺少 clientOrderToken");
        }
        resolvePayChannel(dto.getPayChannel());
    }

    private Map<Long, Integer> mergeLines(List<OrderLineDTO> items) {
        Map<Long, Integer> merged = new LinkedHashMap<>();
        for (OrderLineDTO line : items) {
            if (line == null || line.getFoodId() == null || line.getQuantity() == null) {
                throw new BizException("商品或数量不能为空");
            }
            if (line.getQuantity() < 1 || line.getQuantity() > MAX_QTY) {
                throw new BizException("数量须在 1–99 之间");
            }
            merged.merge(line.getFoodId(), line.getQuantity(), Integer::sum);
            if (merged.get(line.getFoodId()) > MAX_QTY) {
                throw new BizException("同一菜品单次最多购买 99 份");
            }
        }
        return merged;
    }

    private List<ResolvedLine> resolveLines(Map<Long, Integer> merged) {
        List<ResolvedLine> lines = new ArrayList<>();
        for (Map.Entry<Long, Integer> e : merged.entrySet()) {
            FoodItem food = foodItemMapper.selectById(e.getKey());
            if (food == null) {
                throw new BizException("商品不存在");
            }
            if (!Integer.valueOf(FoodItemStatus.ON_SHELF.getCode()).equals(food.getStatus())) {
                throw new BizException("「" + food.getName() + "」已下架，无法下单");
            }
            if (food.getStock() == null || food.getStock() < e.getValue()) {
                int left = food.getStock() == null ? 0 : food.getStock();
                throw new BizException("「" + food.getName() + "」库存不足，当前仅剩 " + left + " 份");
            }
            BigDecimal amount = food.getPrice().multiply(BigDecimal.valueOf(e.getValue()));
            lines.add(new ResolvedLine(food, e.getValue(), amount));
        }
        return lines;
    }

    private void assertIdempotent(Long userId, String token) {
        String key = IDEM_KEY_PREFIX + userId + ":" + token.trim();
        try {
            Boolean ok = stringRedisTemplate.opsForValue()
                    .setIfAbsent(key, "1", Duration.ofMinutes(30));
            if (Boolean.FALSE.equals(ok)) {
                throw new BizException("请勿重复提交订单");
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Redis 不可用，跳过下单幂等校验: {}", e.getMessage());
        }
    }

    private static String buildOrderNo(Long userId) {
        String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        int rnd = ThreadLocalRandom.current().nextInt(100, 1000);
        return "CF" + time + String.format("%04d", userId % 10000) + rnd;
    }

    /** 未传渠道时默认微信支付；仍模拟成功，不调微信接口。 */
    private static String resolvePayChannel(String payChannel) {
        if (!StringUtils.hasText(payChannel)) {
            return PAY_WECHAT;
        }
        String channel = payChannel.trim().toUpperCase();
        if (PAY_WECHAT.equals(channel) || PAY_MOCK.equals(channel)) {
            return channel;
        }
        throw new BizException("暂不支持该支付方式");
    }

    private static String blankToNull(String s) {
        return StringUtils.hasText(s) ? s.trim() : null;
    }

    private String normalizeStatus(String status) {
        if (!StringUtils.hasText(status)) {
            return null;
        }
        String st = status.trim();
        if (!STATUS_PAID.equals(st) && !STATUS_ACCEPTED.equals(st)
                && !STATUS_COMPLETED.equals(st) && !STATUS_CANCELLED.equals(st)) {
            throw new BizException("status 取值不合法");
        }
        return st;
    }

    private String loadShopName(Long merchantId) {
        Merchant m = merchantMapper.selectById(merchantId);
        return m == null ? "店铺" : m.getShopName();
    }

    private OrderSummaryVO toSummaryVo(FoodOrder row, String shopName) {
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

    private OrderDetailVO toDetailVo(FoodOrder order) {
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

    private Long requireStudentUser(String message) {
        Long curId = UserContext.getUserId();
        if (curId == null) {
            throw new BizException("请先登录");
        }
        Integer roleId = UserContext.getRoleId();
        if (roleId == null || roleId != ROLE_USER) {
            throw new BizException(message);
        }
        return curId;
    }

    private Long requireMerchantUser(String message) {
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
        return shops.get(0).getId();
    }

    /** 当前登录商家是否拥有该订单所属店铺。 */
    private void assertMerchantOwnsOrder(Long merchantId, FoodOrder order) {
        if (merchantId == null || order.getMerchantId() == null || !merchantId.equals(order.getMerchantId())) {
            throw new BizException("该订单不属于你的店铺");
        }
    }

    private static final class ResolvedLine {
        private final FoodItem food;
        private final int quantity;
        private final BigDecimal amount;

        private ResolvedLine(FoodItem food, int quantity, BigDecimal amount) {
            this.food = food;
            this.quantity = quantity;
            this.amount = amount;
        }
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
        Long merchantId = requireMerchantUser("只有商家可以查看订单统计");
        LocalDate toDate = parseStatDate(to, LocalDate.now());
        LocalDate fromDate = parseStatDate(from, toDate.minusDays(6));
        if (fromDate.isAfter(toDate)) {
            throw new BizException("开始日期不能晚于结束日期");
        }
        if (ChronoUnit.DAYS.between(fromDate, toDate) > 365) {
            throw new BizException("统计跨度不能超过 366 天");
        }
        LocalDateTime start = fromDate.atStartOfDay();
        LocalDateTime end = toDate.plusDays(1).atStartOfDay();

        OrderStatsSummaryVO summary = merchantOrderStatsMapper.selectSummary(merchantId, start, end);
        MerchantOrderStatsVO vo = new MerchantOrderStatsVO();
        vo.setFrom(fromDate.toString());
        vo.setTo(toDate.toString());
        vo.setOrderCount(summary == null || summary.getOrderCount() == null ? 0L : summary.getOrderCount());
        vo.setPayAmount(summary == null || summary.getPayAmount() == null
                ? BigDecimal.ZERO : summary.getPayAmount());
        Long pending = merchantOrderStatsMapper.countPending(merchantId);
        vo.setPendingCount(pending == null ? 0L : pending);

        Map<String, OrderDailyStatVO> byDate = new LinkedHashMap<>();
        for (OrderDailyStatVO row : merchantOrderStatsMapper.selectDaily(merchantId, start, end)) {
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

        List<OrderCategoryStatVO> categories = merchantOrderStatsMapper.selectByCategory(merchantId, start, end);
        vo.setCategories(categories == null ? List.of() : categories);
        List<OrderFoodStatVO> topFoods = merchantOrderStatsMapper.selectTopFoods(merchantId, start, end, 8);
        vo.setTopFoods(topFoods == null ? List.of() : topFoods);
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
    public PageVO<OrderSummaryVO> listMerchantOrders(String status, Integer page, Integer size) {
        Long merchantId = requireMerchantUser("只有商家可以查看订单");
        String st = normalizeStatus(status);
        int p = (page == null || page < 1) ? DEFAULT_PAGE : page;
        int s = (size == null || size < 1) ? DEFAULT_SIZE : Math.min(size, MAX_PAGE_SIZE);
        int total = foodOrderMapper.countByMerchantId(merchantId, st);
        List<FoodOrder> rows = foodOrderMapper.selectByMerchantId(merchantId, st, (p - 1) * s, s);
        List<OrderSummaryVO> list = new ArrayList<>();
        for (FoodOrder row : rows) {
            list.add(toSummaryVo(row, loadShopName(row.getMerchantId())));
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
        Long merchantId = requireMerchantUser("只有商家可以接单");
        if (orderId == null) {
            throw new BizException("orderId 不能为空");
        }
        FoodOrder order = foodOrderMapper.selectById(orderId);
        if (order == null) {
            throw new BizException("订单不存在");
        }
        assertMerchantOwnsOrder(merchantId, order);
        if (!STATUS_PAID.equals(order.getStatus())) {
            throw new BizException("只有待接单的已支付订单可以接单");
        }
        FoodOrder update = new FoodOrder();
        update.setId(orderId);
        update.setStatus(STATUS_ACCEPTED);
        update.setAcceptedAt(LocalDateTime.now());
        if (foodOrderMapper.updateStatus(update) != 1) {
            throw new BizException("接单失败");
        }
        notifyOrderStatus(order, "订单已接单", "你的订单 " + order.getOrderNo() + " 已被商家接单，正在准备中。");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelOrder(Long orderId) {
        Long merchantId = requireMerchantUser("只有商家可以取消订单");
        if (orderId == null) {
            throw new BizException("orderId 不能为空");
        }

        FoodOrder order = foodOrderMapper.selectById(orderId);
        if (order == null) {
            throw new BizException("订单不存在");
        }
        assertMerchantOwnsOrder(merchantId, order);
        if (!STATUS_PAID.equals(order.getStatus())) {
            throw new BizException("商家已接单或订单已结束，无法拒单");
        }

        FoodOrder update = new FoodOrder();
        update.setId(orderId);
        update.setStatus(STATUS_CANCELLED);
        update.setCancelledAt(LocalDateTime.now());
        if (foodOrderMapper.updateStatus(update) != 1) {
            throw new BizException("取消失败");
        }

        List<OrderItem> items = orderItemMapper.selectByOrderId(orderId);
        for (OrderItem item : items) {
            foodItemMapper.restoreStock(item.getFoodId(), item.getQuantity());
        }
        notifyOrderStatus(order, "订单已被取消", "很抱歉，你的订单 " + order.getOrderNo() + " 已被商家取消。");
    }

    @Override
    public void completeOrder(Long orderId) {
        Long merchantId = requireMerchantUser("只有商家可以完成订单");
        if (orderId == null) {
            throw new BizException("orderId 不能为空");
        }

        FoodOrder order = foodOrderMapper.selectById(orderId);
        if (order == null) {
            throw new BizException("订单不存在");
        }
        assertMerchantOwnsOrder(merchantId, order);
        if (!STATUS_ACCEPTED.equals(order.getStatus())) {
            throw new BizException("只有已接单的订单可以完成");
        }

        FoodOrder update = new FoodOrder();
        update.setId(orderId);
        update.setStatus(STATUS_COMPLETED);
        update.setCompletedAt(LocalDateTime.now());
        if (foodOrderMapper.updateStatus(update) != 1) {
            throw new BizException("完成失败");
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
}
