package com.campus.food.campusfood.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.campus.food.campusfood.entity.UserCartItem;
import com.campus.food.campusfood.vo.CartItemRowVO;

/**
 * {@code user_cart} MyBatis Mapper。
 *
 * @author yang
 * @since 2026-12-10
 */
@Mapper
public interface UserCartMapper {

    /**
     * 查询用户购物车，联表带出菜品与店铺实时状态。
     */
    List<CartItemRowVO> selectByUserId(@Param("userId") Long userId);

    /**
     * 查询用户购物车中的单个菜品行。
     */
    CartItemRowVO selectByUserIdAndFoodId(@Param("userId") Long userId,
            @Param("foodId") Long foodId);

    /**
     * 购物车总件数。
     */
    int sumQuantity(@Param("userId") Long userId);

    /**
     * 新增或覆盖数量（user_id + food_id 唯一）。
     */
    int upsert(UserCartItem item);

    /**
     * 修改数量。
     */
    int updateQuantity(@Param("userId") Long userId,
            @Param("foodId") Long foodId,
            @Param("quantity") Integer quantity);

    /**
     * 移除单个菜品。
     */
    int deleteByFoodId(@Param("userId") Long userId,
            @Param("foodId") Long foodId);

    /**
     * 清空某店铺的全部菜品。
     */
    int deleteByMerchantId(@Param("userId") Long userId,
            @Param("merchantId") Long merchantId);

    /**
     * 下单成功后移除已结算的菜品。
     */
    int deleteByFoodIds(@Param("userId") Long userId,
            @Param("foodIds") List<Long> foodIds);

    /**
     * 清空用户购物车。
     */
    int deleteAll(@Param("userId") Long userId);
}