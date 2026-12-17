package com.campus.food.campusfood.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.campus.food.campusfood.interceptor.InternalAuthInterceptor;

import feign.RequestInterceptor;

/**
 * 为所有 Feign 服务间请求自动附加内部令牌。
 *
 * @author yang
 * @since 2026-12-17
 */
@Configuration
public class InternalFeignConfig {

    @Bean
    public RequestInterceptor internalTokenRequestInterceptor(
            @Value("${app.internal.token:campus-food-internal-dev-token}") String token) {
        return template -> template.header(InternalAuthInterceptor.HEADER, token);
    }
}
