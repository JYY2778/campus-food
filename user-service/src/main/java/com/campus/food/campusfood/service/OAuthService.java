package com.campus.food.campusfood.service;

import com.campus.food.campusfood.dto.OAuthCallbackDTO;
import com.campus.food.campusfood.vo.LoginVO;
import com.campus.food.campusfood.vo.OAuthUrlVO;

/**
 * 微信 / QQ 第三方登录（课设 Mock 授权）。
 *
 * @author yang
 * @since 2026-11-24
 */
public interface OAuthService {

    /**
     * 获取第三方授权页地址（Mock 假授权页）。
     *
     * @param provider 提供方，WECHAT / QQ，大小写不敏感
     * @return 授权页地址
     * @throws com.campus.food.campusfood.exception.BizException 提供方不支持时
     */
    OAuthUrlVO authorizeUrl(String provider);

    /**
     * 授权回调登录。已绑定 OpenId 直接登录；未绑定则自动注册普通用户并绑定。
     *
     * @param provider 提供方，WECHAT / QQ，大小写不敏感
     * @param dto      第三方回传的 code，不可为空
     * @return 与密码登录一致的用户信息与 JWT
     * @throws com.campus.food.campusfood.exception.BizException 提供方不支持、code 为空或绑定账号状态异常时
     */
    LoginVO callback(String provider, OAuthCallbackDTO dto);
}