package com.campus.food.campusfood.entity;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 购物车项，对应 {@code user_cart}。同一用户同一菜品唯一。
 *
 * @author yang
 * @since 2026-12-10
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserCartItem {

    private Long id;

    private Long userId;

    private Long foodId;

    private Integer quantity;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}