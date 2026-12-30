package com.campus.food.campusfood.config;

import com.campus.food.campusfood.interceptor.JwtAuthInterceptor;
import com.campus.food.campusfood.interceptor.InternalAuthInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 注册 MVC 拦截器。登录和注册不走 JWT，其余路径默认校验。
 *
 * @author yang
 * @since 2026-10-16
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final JwtAuthInterceptor jwtAuthInterceptor;
    private final InternalAuthInterceptor internalAuthInterceptor;

    /**
     * @param jwtAuthInterceptor    JWT 拦截器
     * @param internalAuthInterceptor 服务间内部令牌拦截器
     */
    public WebMvcConfig(JwtAuthInterceptor jwtAuthInterceptor,
                        InternalAuthInterceptor internalAuthInterceptor) {
        this.jwtAuthInterceptor = jwtAuthInterceptor;
        this.internalAuthInterceptor = internalAuthInterceptor;
    }

    /**
     * 全局挂载 JWT 拦截器。登录、注册和错误页排除，避免未登录用户无法拿到令牌。
     *
     * @param registry 拦截器注册表
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(jwtAuthInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns(
                        "/auth/register",
                        "/auth/login",
                        "/auth/code",
                        "/auth/oauth/**",
                        "/user/ping",
                        "/user/notices",
                        "/food/ping",
                        "/merchant/ping",
                        "/order/ping",
                        "/internal/**",
                        "/ws/**",
                        "/uploads/**",
                        "/error"
                );
        registry.addInterceptor(internalAuthInterceptor)
                .addPathPatterns("/internal/**");
    }
}
