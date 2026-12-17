package com.campus.food.campusfood.interceptor;

import com.campus.food.campusfood.common.UserContext;
import com.campus.food.campusfood.entity.User;
import com.campus.food.campusfood.mapper.UserMapper;
import com.campus.food.campusfood.util.JwtUtil;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 校验请求头中的 JWT，并将用户写入 {@link UserContext}。
 * 美食浏览类 GET、拼单列表/详情 GET 放行，其余业务接口必须带有效令牌。
 *
 * @author yang
 * @since 2026-10-16
 */
@Component
public class JwtAuthInterceptor implements HandlerInterceptor {

    private final JwtUtil jwtUtil;
    private final UserMapper userMapper;

    /**
     * @param jwtUtil    JWT 解析工具
     * @param userMapper 用于校验账号是否仍存在且未被封禁
     */
    public JwtAuthInterceptor(JwtUtil jwtUtil, UserMapper userMapper) {
        this.jwtUtil = jwtUtil;
        this.userMapper = userMapper;
    }

    /**
     * 解析并校验令牌。公开的美食浏览 GET、拼单列表/详情 GET 直接放行，其余请求成功后写入 {@link UserContext}。
     *
     * @param request  当前请求
     * @param response 校验失败时写入 401 JSON，不进入控制器
     * @param handler  目标处理器，此处不使用
     * @return 放行返回 true，校验失败返回 false
     * @throws Exception 写出 401 响应失败时
     */
    @Override
    public boolean preHandle(@NonNull HttpServletRequest request,
                             @NonNull HttpServletResponse response,
                             @NonNull Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        // 店铺和拼单的公开查询可以携带登录态。
        if (isPublicBrowseWithOptionalUser(request)) {
            bindUserIfTokenPresent(request);
            return true;
        }

        // 美食浏览类 GET 公开；有合法令牌时仍解析登录态，供详情记录浏览历史。
        // /food/recommend、POST 评价等非公开接口仍须 JWT。
        if (isPublicFoodBrowse(request)) {
            bindUserIfTokenPresent(request);
            return true;
        }

        String headerValue = request.getHeader(jwtUtil.getHeaderName());
        String token = jwtUtil.resolveToken(headerValue);
        if (token == null) {
            writeUnauthorized(response, "未登录或 Token 缺失");
            return false;
        }

        try {
            if (!jwtUtil.validateToken(token)) {
                writeUnauthorized(response, "Token 无效或已过期");
                return false;
            }
            Long userId = jwtUtil.getUserId(token);
            Integer roleId = jwtUtil.getRoleId(token);
            if (userId == null || !isActiveUser(userId)) {
                writeUnauthorized(response, "Token 无效或已过期");
                return false;
            }
            UserContext.set(userId, roleId);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            writeUnauthorized(response, "Token 无效或已过期");
            return false;
        }
    }

    /**
     * 请求处理完成后清理当前线程的用户身份。
     *
     * <p>无论处理器是否抛异常都会回调；但只有 {@code preHandle} 返回 {@code true} 时才会执行。
     * 这里调用 {@link UserContext#clear()}，避免线程池复用导致用户身份串号。
     *
     * @param request  当前请求
     * @param response 当前响应
     * @param handler  被执行的处理器
     * @param ex       处理器抛出的异常，正常结束时为 {@code null}
     */
    @Override
    public void afterCompletion(@NonNull HttpServletRequest request,
                                @NonNull HttpServletResponse response,
                                @NonNull Object handler,
                                @Nullable Exception ex) {
        UserContext.clear();
    }

    /** 仅开放店铺与拼单的列表和详情读取。 */
    private boolean isPublicBrowseWithOptionalUser(HttpServletRequest request) {
        if (!"GET".equalsIgnoreCase(request.getMethod())) {
            return false;
        }
        String uri = requestPathWithoutQuery(request);
        if (uri == null) {
            return false;
        }
        return uri.matches("/merchant/(?:list|get/[0-9]+)/?")
                || uri.matches(".*/social/meal-activities/?$")
                || uri.matches(".*/social/meal-activities/\\d+/?$");
    }

    /**
     * 公开接口上可选登录：有合法 Token 则写入 {@link UserContext}，没有或无效则当游客。
     */
    private void bindUserIfTokenPresent(HttpServletRequest request) {
        String headerValue = request.getHeader(jwtUtil.getHeaderName());
        String token = jwtUtil.resolveToken(headerValue);
        if (token == null) {
            return;
        }
        try {
            if (!jwtUtil.validateToken(token)) {
                return;
            }
            Long userId = jwtUtil.getUserId(token);
            if (userId == null || !isActiveUser(userId)) {
                return;
            }
            UserContext.set(userId, jwtUtil.getRoleId(token));
        } catch (JwtException | IllegalArgumentException e) {
            // 公开浏览不因坏 Token 拦下
        }
    }

    /** 公开美食浏览：分类/轮播/列表/搜索、营销活动、详情、评价列表（均为 GET） */
    private boolean isPublicFoodBrowse(HttpServletRequest request) {
        if (!"GET".equalsIgnoreCase(request.getMethod())) {
            return false;
        }
        String uri = requestPathWithoutQuery(request);
        if (uri == null) {
            return false;
        }
        return uri.matches(".*/food/categories/?$")
                || uri.matches(".*/food/banners/?$")
                || uri.matches(".*/food/list/?$")
                || uri.matches(".*/food/search/?$")
                || uri.matches(".*/food/campaigns/?$")
                || uri.matches(".*/food/\\d+/?$")
                || uri.matches(".*/food/\\d+/reviews/?$")
                || uri.matches(".*/food/reviews/\\d+/replies/?$");
    }

    /** JWT 验签通过后仍需确认账号未被封禁或删除，封禁即时对旧令牌生效。 */
    private boolean isActiveUser(Long userId) {
        User user = userMapper.selectById(userId);
        return user != null
                && (user.getDeleted() == null || user.getDeleted() == 0)
                && Integer.valueOf(1).equals(user.getStatus());
    }

    private static String requestPathWithoutQuery(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri == null) {
            return null;
        }
        int q = uri.indexOf('?');
        return q >= 0 ? uri.substring(0, q) : uri;
    }

    /** 返回 401 JSON，不进入 Controller */
    private void writeUnauthorized(HttpServletResponse response, String msg) throws Exception {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        String safe = msg.replace("\\", "\\\\").replace("\"", "\\\"");
        response.getWriter().write("{\"code\":401,\"message\":\"" + safe + "\"}");
    }
}
