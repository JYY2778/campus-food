package com.campus.food.campusfood.service;

import java.util.List;

import com.campus.food.campusfood.vo.CartItemVO;

/**
 * 购物车业务：加购、改量、移除、清空与计数。所有登录角色均可使用。
 *
 * @author yang
 * @since 2026-12-10
 */
public interface CartService {

    /**
     * 当前用户购物车（联表带出菜品与店铺实时状态）。
     */
    List<CartItemVO> listMyCart();

    /**
     * 加入购物车；已存在则累加。超过库存或单件 99 上限时抛业务异常，不自动截断。
     *
     * @param foodId   菜品 ID
     * @param quantity 数量，null 按 1 处理
     * @return 该菜品在购物车中的最新行
     */
    CartItemVO addItem(Long foodId, Integer quantity);

    /**
     * 修改数量。超过当前库存时抛业务异常，不自动截断。
     *
     * @param foodId   菜品 ID
     * @param quantity 目标数量，1–99
     * @return 该菜品在购物车中的最新行
     */
    CartItemVO updateQuantity(Long foodId, Integer quantity);

    /**
     * 移除单个菜品。
     */
    void removeItem(Long foodId);

    /**
     * 清空购物车；传 merchantId 时只清该店铺。
     */
    void clear(Long merchantId);

    /**
     * 购物车总件数，用于角标。
     */
    int count();
}
