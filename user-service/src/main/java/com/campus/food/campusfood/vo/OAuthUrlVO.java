package com.campus.food.campusfood.vo;

import lombok.Data;

/**
 * 第三方授权页地址，对应 {@code GET /auth/oauth/{provider}/url}。
 *
 * @author yang
 * @since 2026-11-24
 */
@Data
public class OAuthUrlVO {

    /**
     * 授权页地址。课设为 Mock 假授权页，不会真实跳转微信/QQ。
     */
    private String url;
}