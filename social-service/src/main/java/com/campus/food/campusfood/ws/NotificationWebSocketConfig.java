package com.campus.food.campusfood.ws;

import com.campus.food.campusfood.entity.User;
import com.campus.food.campusfood.mapper.UserMapper;
import com.campus.food.campusfood.util.JwtUtil;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;

/** 浏览器 WebSocket 握手无法设置 Authorization，改为校验查询参数中的令牌。 */
@Configuration(proxyBeanMethods = false)
@EnableWebSocket
public class NotificationWebSocketConfig implements WebSocketConfigurer, HandshakeInterceptor {

    private final NotificationWebSocketHandler handler;
    private final JwtUtil jwt;
    private final UserMapper users;
    private final String[] origins;

    public NotificationWebSocketConfig(NotificationWebSocketHandler handler, JwtUtil jwt,
            UserMapper users, @Value("${notifications.allowed-origins:http://localhost:5173,http://127.0.0.1:5173}")
            String[] origins) {
        this.handler = handler;
        this.jwt = jwt;
        this.users = users;
        this.origins = origins;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ws/notifications")
                .addInterceptors(this)
                .setAllowedOrigins(origins);
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
            WebSocketHandler wsHandler, Map<String, Object> attributes) {
        String token = UriComponentsBuilder.fromUri(request.getURI()).build()
                .getQueryParams().getFirst("token");
        if (token != null && !token.isBlank()) {
            try {
                Claims claims = jwt.parseToken(token);
                Long userId = claims.get(JwtUtil.CLAIM_USER_ID, Long.class);
                if (userId != null && claims.getExpiration() != null) {
                    User user = users.selectById(userId);
                    if (user != null && Integer.valueOf(1).equals(user.getStatus())
                            && (user.getDeleted() == null || user.getDeleted() == 0)) {
                        attributes.put("userId", userId);
                        attributes.put("expiresAt", claims.getExpiration().getTime());
                        return true;
                    }
                }
            } catch (JwtException | IllegalArgumentException ignored) {
                // 无效令牌统一返回 401，不记录含令牌的请求地址。
            }
        }
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        return false;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
            WebSocketHandler wsHandler, Exception exception) {
    }
}
