package com.campus.food.campusfood.controller;

import com.campus.food.campusfood.dto.OAuthCallbackDTO;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.service.OAuthService;
import com.campus.food.campusfood.vo.LoginVO;
import com.campus.food.campusfood.vo.OAuthUrlVO;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 微信 / QQ 第三方登录，无需 JWT。课设 Mock 假授权页。
 *
 * @author yang
 * @since 2026-11-24
 */
@RestController
@RequestMapping("/auth/oauth")
public class OAuthController {

    @Autowired
    private OAuthService oAuthService;

    /**
     * 获取第三方授权页地址。
     *
     * @param provider WECHAT / QQ，大小写不敏感
     * @return 授权页地址
     * @throws BizException 提供方不支持时
     */
    @GetMapping("/{provider}/url")
    public OAuthUrlVO authorizeUrl(@PathVariable String provider) {
        return oAuthService.authorizeUrl(provider);
    }

    /**
     * 授权回调登录。已绑定直接登录，未绑定自动注册并绑定。
     *
     * @param provider WECHAT / QQ，大小写不敏感
     * @param dto      第三方回传的 code
     * @return 与密码登录一致的用户信息与 JWT
     * @throws BizException 提供方不支持、code 为空或账号状态异常时
     */
    @PostMapping("/{provider}/callback")
    public LoginVO callback(@PathVariable String provider, @RequestBody OAuthCallbackDTO dto) {
        return oAuthService.callback(provider, dto);
    }
}