package com.campus.food.campusfood.ws;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 按用户保存本实例上的连接。同一用户的多个标签页分别接收通知。 */
@Component
public class NotificationWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(NotificationWebSocketHandler.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    private final Map<Long, Map<String, WebSocketSession>> sessions = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        session.setTextMessageSizeLimit(1024);
        // 心跳和业务推送可能并发写入同一个连接。
        WebSocketSession writer = new ConcurrentWebSocketSessionDecorator(session, 5000, 256 * 1024);
        sessions.compute(userId(session), (id, connections) -> {
            if (connections == null) {
                connections = new ConcurrentHashMap<>();
            }
            connections.put(session.getId(), writer);
            return connections;
        });
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        try {
            if ("PING".equals(JSON.readTree(message.getPayload()).path("type").asText())) {
                Map<String, WebSocketSession> connections = sessions.get(userId(session));
                if (connections != null) {
                    send(connections.get(session.getId()), new TextMessage("{\"type\":\"PONG\"}"));
                }
            }
        } catch (JsonProcessingException ignored) {
            disconnect(session, CloseStatus.BAD_DATA);
        }
    }

    /** 通知只作实时提醒，单个连接异常不应中断消息保存或影响其他接收者。 */
    public void sendToUser(Long userId, Map<String, Object> payload) {
        Map<String, WebSocketSession> connections = sessions.get(userId);
        if (connections == null) {
            return;
        }
        try {
            TextMessage message = new TextMessage(JSON.writeValueAsString(payload));
            connections.values().forEach(session -> send(session, message));
        } catch (JsonProcessingException ex) {
            log.warn("通知序列化失败，已跳过本次推送");
        }
    }

    private void send(WebSocketSession session, TextMessage message) {
        if (session == null) {
            return;
        }
        if (System.currentTimeMillis() >= (long) session.getAttributes().get("expiresAt")) {
            disconnect(session, CloseStatus.POLICY_VIOLATION);
            return;
        }
        try {
            session.sendMessage(message);
        } catch (IOException | RuntimeException ex) {
            disconnect(session, CloseStatus.SERVER_ERROR);
        }
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        disconnect(session, CloseStatus.SERVER_ERROR);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.computeIfPresent(userId(session), (id, connections) -> {
            connections.remove(session.getId());
            return connections.isEmpty() ? null : connections;
        });
    }

    private void disconnect(WebSocketSession session, CloseStatus status) {
        afterConnectionClosed(session, status);
        try {
            session.close(status);
        } catch (IOException | RuntimeException ignored) {
            // 已移除连接，底层传输可能已经断开。
        }
    }

    private Long userId(WebSocketSession session) {
        return (Long) session.getAttributes().get("userId");
    }
}
