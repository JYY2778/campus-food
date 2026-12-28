package com.campus.food.campusfood.service.impl;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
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
import com.campus.food.campusfood.dto.OrderLineDTO;
import com.campus.food.campusfood.dto.PlaceOrderDTO;
import com.campus.food.campusfood.entity.FoodItem;
import com.campus.food.campusfood.entity.FoodOrder;
import com.campus.food.campusfood.entity.Merchant;
import com.campus.food.campusfood.entity.OrderItem;
import com.campus.food.campusfood.entity.PaymentRecord;
import com.campus.food.campusfood.enums.FoodItemStatus;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.mapper.CampaignStatMapper;
import com.campus.food.campusfood.mapper.FoodItemMapper;
import com.campus.food.campusfood.mapper.FoodOrderMapper;
import com.campus.food.campusfood.mapper.MerchantMapper;
import com.campus.food.campusfood.mapper.OrderItemMapper;
import com.campus.food.campusfood.mapper.PaymentRecordMapper;
import com.campus.food.campusfood.mapper.UserCartMapper;
import com.campus.food.campusfood.service.OrderService;
import com.campus.food.campusfood.vo.OrderDetailVO;
import com.campus.food.campusfood.vo.OrderPlaceVO;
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

    private static final int MERCHANT_AUDIT_PASS = 1;
    private static final int MERCHANT_OPEN = 1;

    private static final String STATUS_PAID = "PAID";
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

    private final OrderPromotionCalculator orderPromotionCalculator;
    private final OrderAssembler orderAssembler;
    private final FoodOrderMapper foodOrderMapper;
    private final OrderItemMapper orderItemMapper;
    private final PaymentRecordMapper paymentRecordMapper;
    private final FoodItemMapper foodItemMapper;
    private final MerchantMapper merchantMapper;
    private final UserCartMapper userCartMapper;
    private final CampaignStatMapper campaignStatMapper;
    private final StringRedisTemplate stringRedisTemplate;

    /**
     * @param foodOrderMapper     订单主表
     * @param orderItemMapper     明细
     * @param paymentRecordMapper 支付记录
     * @param foodItemMapper      菜品（扣库存）
     * @param merchantMapper      店铺营业状态
     * @param orderPromotionCalculator 订单优惠计算
     * @param orderAssembler      订单 VO 组装
     * @param userCartMapper      下单后清空已结算的购物车项
     * @param campaignStatMapper  营销活动效果统计
     * @param stringRedisTemplate 幂等令牌
     */
    @Autowired
    public OrderServiceImpl(FoodOrderMapper foodOrderMapper,
            OrderItemMapper orderItemMapper,
            PaymentRecordMapper paymentRecordMapper,
            FoodItemMapper foodItemMapper,
            MerchantMapper merchantMapper,
            OrderPromotionCalculator orderPromotionCalculator,
            OrderAssembler orderAssembler,
            UserCartMapper userCartMapper,
            CampaignStatMapper campaignStatMapper,
            StringRedisTemplate stringRedisTemplate) {
        this.orderPromotionCalculator = orderPromotionCalculator;
        this.orderAssembler = orderAssembler;
        this.foodOrderMapper = foodOrderMapper;
        this.orderItemMapper = orderItemMapper;
        this.paymentRecordMapper = paymentRecordMapper;
        this.foodItemMapper = foodItemMapper;
        this.merchantMapper = merchantMapper;
        this.userCartMapper = userCartMapper;
        this.campaignStatMapper = campaignStatMapper;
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
        Long userId = requireLoginUser();
        validatePlaceOrder(dto);

        // 合并同菜品数量；按数据库价格、库存、上架状态校验并计算金额。
        Map<Long, Integer> merged = mergeLines(dto.getItems());
        List<ResolvedLine> lines = resolveLines(merged);
        // 一次订单只能结算同一家店铺的菜品。
        Long merchantId = lines.get(0).food.getMerchantId();
        for (ResolvedLine line : lines) {
            if (!merchantId.equals(line.food.getMerchantId())) {
                throw new BizException("请分开结算不同店铺的菜品");
            }
        }

        // 商家必须未删除、审核通过且营业中。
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

        // 同一 userId + clientOrderToken 只能占位一次，防止重复提交。
        assertIdempotent(userId, dto.getClientOrderToken());

        // 逐菜原子扣库存；任一菜品影响行数不为 1 就抛异常，事务回滚已扣库存。
        BigDecimal total = BigDecimal.ZERO;
        for (ResolvedLine line : lines) {
            if (foodItemMapper.tryDecrementStock(line.food.getId(), line.quantity) != 1) {
                throw new BizException("「" + line.food.getName() + "」库存不足，下单失败");
            }
            total = total.add(line.amount);
        }

        LocalDateTime now = LocalDateTime.now();
        String orderNo = buildOrderNo(userId);

        // 写订单主表：模拟支付成功，直接记为 PAID。
        FoodOrder order = new FoodOrder();
        order.setOrderNo(orderNo);
        order.setUserId(userId);
        order.setMerchantId(merchantId);
        order.setTotalAmount(total);
        orderPromotionCalculator.applyBestPromotion(order, now);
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

        // 写模拟支付记录，不调用真实支付接口。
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

        // 使用了活动的订单同步累加营销效果统计（按用户去重参与人数）。
        if (order.getCampaignId() != null) {
            int activeOrders = foodOrderMapper.countActiveCampaignOrders(order.getCampaignId(), userId);
            campaignStatMapper.addOrderStat(order.getCampaignId(), now.toLocalDate(),
                    activeOrders == 1 ? 1 : 0, order.getPayAmount());
        }

        // 下单成功后移除已结算的购物车项（购物车可能为空，删除无副作用）
        userCartMapper.deleteByFoodIds(userId, new ArrayList<>(merged.keySet()));

        OrderPlaceVO vo = new OrderPlaceVO();
        vo.setOrderId(order.getId());
        vo.setOrderNo(orderNo);
        vo.setStatus(STATUS_PAID);
        vo.setPayAmount(order.getPayAmount());
        return vo;
    }

    /**
     * {@inheritDoc}
     *
     * <p>
     * 只查当前登录用户自己下的单，可按状态筛。
     */
    @Override
    public PageVO<OrderSummaryVO> listMyOrders(String status, Integer page, Integer size) {
        Long userId = requireLoginUser();
        // 学生端把 待接单+已接单 合并为「进行中」筛选
        String st = "ONGOING".equalsIgnoreCase(status == null ? "" : status.trim())
                ? "ONGOING"
                : OrderStatusSupport.normalizeStatus(status);
        int p = (page == null || page < 1) ? DEFAULT_PAGE : page;
        int s = (size == null || size < 1) ? DEFAULT_SIZE : Math.min(size, MAX_PAGE_SIZE);
        int total = foodOrderMapper.countByUserId(userId, st);
        List<FoodOrder> rows = foodOrderMapper.selectByUserId(userId, st, com.campus.food.campusfood.util.PageUtils.offset(p, s), s);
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
     * 不是本人的订单当无权查看。
     */
    @Override
    public OrderDetailVO getMyOrderDetail(Long orderId) {
        Long userId = requireLoginUser();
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
        return orderAssembler.toDetailVo(order);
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
            // 同一道菜合并后的数量也不能超过 99 份。
            if (merged.get(line.getFoodId()) > MAX_QTY) {
                throw new BizException("同一菜品单次最多购买 99 份");
            }
        }
        return merged;
    }

    private List<ResolvedLine> resolveLines(Map<Long, Integer> merged) {
        List<ResolvedLine> lines = new ArrayList<>();
        for (Map.Entry<Long, Integer> e : merged.entrySet()) {
            // 价格、库存、上架状态都以数据库为准，不使用前端传来的价格。
            FoodItem food = foodItemMapper.selectById(e.getKey());
            if (food == null) {
                throw new BizException("商品不存在");
            }
            if (food.getPrice() == null || food.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
                throw new BizException("「" + food.getName() + "」价格异常，无法下单");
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
        // 幂等占位 key：同一用户 + 同一 clientOrderToken，30 分钟后过期。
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
            // Redis 不可用时降级为不校验幂等，不阻断下单。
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

    /** 交易链路对所有已登录角色开放：学生、商家、管理员都可以购物与下单。 */
    private Long requireLoginUser() {
        Long curId = UserContext.getUserId();
        if (curId == null) {
            throw new BizException("请先登录");
        }
        return curId;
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

}
