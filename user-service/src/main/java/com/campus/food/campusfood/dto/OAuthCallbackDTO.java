package com.campus.food.campusfood.dto;

import lombok.Data;

/**
 * 第三方登录回调请求体，对应 {@code POST /auth/oauth/{provider}/callback}。
 *
 * @author yang
 * @since 2026-11-24
 */
@Data
public class OAuthCallbackDTO {

    /**
     * 第三方授权后回传的 code。课设 Mock：直接把 code 当作 OpenId 使用。
     */
    private String code;
}