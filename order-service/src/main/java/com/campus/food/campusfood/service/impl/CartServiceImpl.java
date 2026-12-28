package com.campus.food.campusfood.service.impl;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.campus.food.campusfood.common.UserContext;
import com.campus.food.campusfood.entity.FoodItem;
import com.campus.food.campusfood.entity.Merchant;
import com.campus.food.campusfood.entity.UserCartItem;
import com.campus.food.campusfood.enums.FoodItemStatus;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.mapper.FoodItemMapper;
import com.campus.food.campusfood.mapper.MerchantMapper;
import com.campus.food.campusfood.mapper.UserCartMapper;
import com.campus.food.campusfood.service.CartService;
import com.campus.food.campusfood.vo.CartItemRowVO;
import com.campus.food.campusfood.vo.CartItemVO;

/**
 * 购物车业务实现。所有登录角色均可使用；菜品与店铺状态每次实时读取，不缓存快照。
 *
 * @author yang
 * @since 2026-12-10
 */
@Service
public class CartServiceImpl implements CartService {

    private static final int MERCHANT_AUDIT_PASS = 1;
    private static final int MERCHANT_OPEN = 1;

    private static final int MAX_QTY = 99;

    private final UserCartMapper userCartMapper;
    private final FoodItemMapper foodItemMapper;
    private final MerchantMapper merchantMapper;

    /**
     * @param userCartMapper 购物车表
     * @param foodItemMapper 菜品状态与库存
     * @param merchantMapper 店铺营业状态
     */
    @Autowired
    public CartServiceImpl(UserCartMapper userCartMapper,
            FoodItemMapper foodItemMapper,
            MerchantMapper merchantMapper) {
        this.userCartMapper = userCartMapper;
        this.foodItemMapper = foodItemMapper;
        this.merchantMapper = merchantMapper;
    }

    @Override
    public List<CartItemVO> listMyCart() {
        Long userId = requireLoginUser();
        List<CartItemVO> list = new ArrayList<>();
        for (CartItemRowVO row : userCartMapper.selectByUserId(userId)) {
            // 库存变化时保留用户填写的数量，只标记库存不足，由前端提示用户调整；
            // 不在查询购物车时静默回写数量。
            list.add(toVo(row));
        }
        return list;
    }

    @Override
    public CartItemVO addItem(Long foodId, Integer quantity) {
        Long userId = requireLoginUser();
        int addQty = quantity == null ? 1 : quantity;
        if (addQty < 1 || addQty > MAX_QTY) {
            throw new BizException("数量须在 1–99 之间");
        }
        FoodItem food = requirePurchasableFood(foodId);
        CartItemRowVO existing = userCartMapper.selectByUserIdAndFoodId(userId, foodId);
        int current = existing == null || existing.getQuantity() == null ? 0 : existing.getQuantity();
        int target = current + addQty;
        if (target > food.getStock()) {
            throw new BizException(current > 0
                    ? "库存不足，当前仅剩 " + food.getStock() + " 份，购物车中已有 " + current + " 份"
                    : "库存不足，当前仅剩 " + food.getStock() + " 份");
        }
        if (target > MAX_QTY) {
            throw new BizException("同一菜品最多加入 99 份");
        }

        UserCartItem item = new UserCartItem();
        item.setUserId(userId);
        item.setFoodId(foodId);
        item.setQuantity(target);
        userCartMapper.upsert(item);
        return toVo(userCartMapper.selectByUserIdAndFoodId(userId, foodId));
    }

    @Override
    public CartItemVO updateQuantity(Long foodId, Integer quantity) {
        Long userId = requireLoginUser();
        if (quantity == null || quantity < 1 || quantity > MAX_QTY) {
            throw new BizException("数量须在 1–99 之间");
        }
        if (userCartMapper.selectByUserIdAndFoodId(userId, foodId) == null) {
            throw new BizException("购物车中没有这道菜");
        }
        FoodItem food = requirePurchasableFood(foodId);
        if (quantity > food.getStock()) {
            throw new BizException("库存不足，当前仅剩 " + food.getStock() + " 份");
        }
        userCartMapper.updateQuantity(userId, foodId, quantity);
        return toVo(userCartMapper.selectByUserIdAndFoodId(userId, foodId));
    }

    @Override
    public void removeItem(Long foodId) {
        Long userId = requireLoginUser();
        if (foodId == null) {
            throw new BizException("foodId 不能为空");
        }
        userCartMapper.deleteByFoodId(userId, foodId);
    }

    @Override
    public void clear(Long merchantId) {
        Long userId = requireLoginUser();
        if (merchantId == null) {
            userCartMapper.deleteAll(userId);
        } else {
            userCartMapper.deleteByMerchantId(userId, merchantId);
        }
    }

    @Override
    public int count() {
        Long userId = requireLoginUser();
        return userCartMapper.sumQuantity(userId);
    }

    private FoodItem requirePurchasableFood(Long foodId) {
        if (foodId == null) {
            throw new BizException("foodId 不能为空");
        }
        FoodItem food = foodItemMapper.selectById(foodId);
        if (food == null || (food.getDeleted() != null && food.getDeleted() != 0)) {
            throw new BizException("商品不存在");
        }
        if (!Integer.valueOf(FoodItemStatus.ON_SHELF.getCode()).equals(food.getStatus())) {
            throw new BizException("「" + food.getName() + "」已下架，暂时不能加购");
        }
        if (food.getStock() == null || food.getStock() <= 0) {
            throw new BizException("「" + food.getName() + "」今日已售罄");
        }
        Merchant merchant = merchantMapper.selectById(food.getMerchantId());
        if (merchant == null || (merchant.getDeleted() != null && merchant.getDeleted() != 0)) {
            throw new BizException("店铺不存在");
        }
        if (merchant.getAuditStatus() == null || merchant.getAuditStatus() != MERCHANT_AUDIT_PASS) {
            throw new BizException("店铺尚未通过审核，暂时不能加购");
        }
        if (merchant.getStatus() == null || merchant.getStatus() != MERCHANT_OPEN) {
            throw new BizException("店铺休息中，暂时不能加购");
        }
        return food;
    }

    private CartItemVO toVo(CartItemRowVO row) {
        CartItemVO vo = new CartItemVO();
        vo.setFoodId(row.getFoodId());
        vo.setMerchantId(row.getMerchantId());
        vo.setShopName(row.getShopName());
        vo.setCampusArea(row.getCampusArea());
        vo.setName(row.getName());
        vo.setPrice(row.getPrice());
        vo.setCoverUrl(row.getCoverUrl());
        int stock = row.getStock() == null ? 0 : row.getStock();
        vo.setStock(stock);
        vo.setQuantity(row.getQuantity() == null ? 1 : row.getQuantity());

        String reason = null;
        if (row.getFoodDeleted() != null && row.getFoodDeleted() != 0) {
            reason = "商品已下架";
        } else if (!Integer.valueOf(FoodItemStatus.ON_SHELF.getCode()).equals(row.getFoodStatus())) {
            reason = "已下架";
        } else if (row.getMerchantDeleted() != null && row.getMerchantDeleted() != 0) {
            reason = "店铺已停用";
        } else if (!Integer.valueOf(MERCHANT_AUDIT_PASS).equals(row.getMerchantAuditStatus())) {
            reason = "店铺审核未通过";
        } else if (!Integer.valueOf(MERCHANT_OPEN).equals(row.getMerchantStatus())) {
            reason = "店铺休息中";
        } else if (stock <= 0) {
            reason = "今日售罄";
        }
        vo.setAvailable(reason == null);
        vo.setStockInsufficient(reason == null && vo.getQuantity() > stock);
        vo.setUnavailableReason(reason);
        return vo;
    }

    private Long requireLoginUser() {
        Long curId = UserContext.getUserId();
        if (curId == null) {
            throw new BizException("请先登录");
        }
        return curId;
    }
}
