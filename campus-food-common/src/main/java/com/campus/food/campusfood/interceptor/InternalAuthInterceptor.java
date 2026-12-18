package com.campus.food.campusfood.interceptor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 服务间内部接口鉴权：/internal/** 必须携带与调用方一致的服务令牌。
 *
 * @author yang
 * @since 2026-12-17
 */
@Component
public class InternalAuthInterceptor implements HandlerInterceptor {

    public static final String HEADER = "X-Internal-Token";

    @Value("${app.internal.token:campus-food-internal-dev-token}")
    private String expectedToken;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        String actual = request.getHeader(HEADER);
        if (actual != null && expectedToken != null && MessageDigest.isEqual(
                actual.getBytes(StandardCharsets.UTF_8), expectedToken.getBytes(StandardCharsets.UTF_8))) {
            return true;
        }
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":401,\"message\":\"内部接口无权访问\"}");
        return false;
    }
}
