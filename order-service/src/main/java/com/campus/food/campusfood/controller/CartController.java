package com.campus.food.campusfood.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.campus.food.campusfood.dto.AddCartItemDTO;
import com.campus.food.campusfood.dto.UpdateCartQuantityDTO;
import com.campus.food.campusfood.service.CartService;
import com.campus.food.campusfood.vo.CartItemVO;

/**
 * 购物车接口，路径 {@code /order/cart}。所有登录角色均可使用。
 *
 * @author yang
 * @since 2026-12-10
 */
@RestController
@RequestMapping("/order/cart")
public class CartController {

    @Autowired
    private CartService cartService;

    /**
     * 我的购物车（菜品与店铺状态实时联查）。
     */
    @GetMapping
    public List<CartItemVO> list() {
        return cartService.listMyCart();
    }

    /**
     * 购物车总件数，用于侧栏角标。
     */
    @GetMapping("/count")
    public Integer count() {
        return cartService.count();
    }

    /**
     * 加入购物车；已存在则累加。
     */
    @PostMapping
    public CartItemVO add(@RequestBody AddCartItemDTO dto) {
        return cartService.addItem(dto == null ? null : dto.getFoodId(),
                dto == null ? null : dto.getQuantity());
    }

    /**
     * 修改某菜品数量。
     */
    @PutMapping("/{foodId}")
    public CartItemVO update(@PathVariable("foodId") Long foodId,
            @RequestBody UpdateCartQuantityDTO dto) {
        return cartService.updateQuantity(foodId, dto == null ? null : dto.getQuantity());
    }

    /**
     * 移除单个菜品。
     */
    @DeleteMapping("/{foodId}")
    public void remove(@PathVariable("foodId") Long foodId) {
        cartService.removeItem(foodId);
    }

    /**
     * 清空购物车；带 {@code merchantId} 时只清该店铺。
     */
    @DeleteMapping
    public void clear(@RequestParam(required = false) Long merchantId) {
        cartService.clear(merchantId);
    }
}
