package com.miniim.transport.websocket;

import com.miniim.transport.MessageListener;
import com.miniim.transport.Session;
import com.miniim.transport.TransportServer;
import com.miniim.transport.TransportType;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
public class WebSocketTransportServer implements TransportServer {

    private final Map<String, WsSession> sessions = new ConcurrentHashMap<>();
    private final Map<Long, String> userSessionMap = new ConcurrentHashMap<>();
    
    private MessageListener messageListener;
    private volatile boolean running;

    @Override
    public TransportType getType() {
        return TransportType.WEBSOCKET;
    }

    @Override
    public void start() {
        running = true;
        log.info("WebSocket transport server started");
    }

    @Override
    public void shutdown() {
        running = false;
        sessions.values().forEach(Session::close);
        sessions.clear();
        userSessionMap.clear();
        log.info("WebSocket transport server shutdown");
    }

    @Override
    public void setMessageListener(MessageListener listener) {
        this.messageListener = listener;
    }

    /**
     * 异步向指定会话发送消息
     * 具体流程如下：
     * 检查会话活跃度，如果会话不存在或未激活，返回失败。
     * 
     * 
     * 
     * 
     * 
     * 
     * @param sessionId
     * @param payload
     * @return CompletableFuture 表示异步操作完成
     */
    @Override
    public CompletableFuture<Void> sendTo(String sessionId, byte[] payload) {
        WsSession session = sessions.get(sessionId);
        log.info("[TRACE] sendTo: 当前位置=WebSocketTransportServer, sessionId={}, sessionExists={}, isActive={}, 接下来=WebSocketSession.sendMessage()",
                sessionId, session != null, session != null ? session.isActive() : "N/A");

        if (session == null || !session.isActive()) {
            log.warn("[TRACE] sendTo: sessionId={} 不存在或不活跃, sessionExists={}, isActive={}, 投递终止",
                    sessionId, session != null, session != null ? session.isActive() : "N/A");
            return CompletableFuture.failedFuture(
                    new TransportException("Session not found: " + sessionId));
        }

        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            WebSocketMessage<?> message;
            if (isTextFrame(payload)) {
                message = new TextMessage(new String(payload, StandardCharsets.UTF_8));
            } else {
                message = new BinaryMessage(ByteBuffer.wrap(payload));
            }

            session.getNativeSession().sendMessage(message);
            future.complete(null);
        } catch (IOException e) {
            future.completeExceptionally(new TransportException("Send failed", e));
        }
        return future;
    }

    /**
     * 异步向指定用户发送消息
     * 具体流程如下：
     * 
     * 从会话映射中根据用户ID获取会话ID。
     * 
     * 如果会话ID不存在，返回失败。
     * 
     * 调用 sendTo 方法发送消息。
     * 
     * @param userId
     * @param payload
     * @return CompletableFuture 表示异步操作完成
     */
    @Override
    public CompletableFuture<Void> sendToUser(Long userId, byte[] payload) {
        String sessionId = userSessionMap.get(userId);
        log.info("[TRACE] sendToUser: 当前位置=WebSocketTransportServer, userId={}, 查userSessionMap得到sessionId={}, 接下来=sendTo({})",
                userId, sessionId, sessionId);
        if (sessionId == null) {
            log.warn("[TRACE] sendToUser: userId={} 不在线(userSessionMap无记录), 投递终止", userId);
            return CompletableFuture.failedFuture(
                    new TransportException("User not online: " + userId));
        }
        return sendTo(sessionId, payload);
    }

    @Override
    public Collection<Session> getActiveSessions() {
        return new ArrayList<>(sessions.values());
    }

    @Override
    public Session getSession(String sessionId) {
        return sessions.get(sessionId);
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    // ---- Internal lifecycle callbacks, called by Gateway handler ----
    /**
     * webSocketSession转为本地自定义session，并存入会话管理
     * 具体流程如下：
     * 
     * 创建 WsSession 对象，封装原始会话信息（如 ID、用户ID等）。
     * 
     * 存储到会话管理中，键为会话ID。
     * 
     * @param nativeSession
     */
    public void onConnectionOpened(WebSocketSession nativeSession) {
        WsSession session = new WsSession(nativeSession);
        sessions.put(session.getSessionId(), session);
        log.info("[TRACE] onConnectionOpened: 当前位置=WebSocketTransportServer, sessionId={}, 当前在线会话数={}, 接下来=等待客户端发AUTH",
                session.getSessionId(), sessions.size());
    }

    /**
     * 断开会话
     * 
     * @param sessionId
     * @param status
     */
    public void onConnectionClosed(String sessionId, CloseStatus status) {
        WsSession session = sessions.remove(sessionId);
        Long removedUserId = (session != null) ? session.getUserId() : null;
        // 可能已被 bindUser() 的 sessions.remove() 提前移除（返回 null）
        if (session != null && session.isAuthenticated()) {
            // 只有当前 session 仍是用户的最新映射时才清理
            String currentSessionId = userSessionMap.get(session.getUserId());
            if (sessionId.equals(currentSessionId)) {
                userSessionMap.remove(session.getUserId());
                log.info("[TRACE] onConnectionClosed: 当前位置=WebSocketTransportServer, sessionId={}, userId={}断开, 已清理userSessionMap, 接下来=无(连接结束)", sessionId, removedUserId);
            } else {
                log.info("[TRACE] onConnectionClosed: sessionId={} 已被新session={}替换, 跳过清除userSessionMap", sessionId, currentSessionId);
            }
        } else {
            log.info("[TRACE] onConnectionClosed: sessionId={}, userId={}, isAuthenticated={}, 未绑定用户或已提前移除, 接下来=无(连接结束)", sessionId, removedUserId, session != null ? session.isAuthenticated() : "N/A");
        }
    }

    /**
     * 解析消息
     * 具体流程如下：
     * 
     * 空检查：如果没有注册消息监听器，直接返回
     * 
     * 获取会话对象：通过 sessionId 找到对应的 WsSession 对象（封装了连接信息、用户ID等上下文）。
     * 
     * 消息类型转换：
     * 
     * 如果是 TextMessage（文本消息，例如 JSON、XML 等）：直接取字节数组。
     * 
     * 如果是 BinaryMessage（二进制消息，例如 Protobuf、自定义二进制协议）：把 ByteBuffer 里的数据拷贝成 byte[]。
     * 
     * 其他类型（Ping/Pong/Close 等不在这里处理）：忽略返回。
     * 
     * 回调业务层：调用 messageListener.onMessage(session, payload)，把统一格式的
     * payload（原始字节）交给上层解析。
     * 
     */
    public void onMessage(String sessionId, WebSocketMessage<?> message) {
        if (messageListener == null) {
            log.warn("Message dropped, messageListener not set for session {}", sessionId);
            return;
        }

        WsSession session = sessions.get(sessionId);
        if (session == null) {
            log.warn("Message dropped, session not found: {}", sessionId);
            return;
        }

        byte[] payload;
        if (message instanceof TextMessage) {
            payload = ((TextMessage) message).asBytes();
        } else if (message instanceof BinaryMessage) {
            ByteBuffer buf = ((BinaryMessage) message).getPayload();
            payload = new byte[buf.remaining()];
            buf.get(payload);
        } else {
            return;
        }

        messageListener.onMessage(session, payload);
    }

    /**
     * 会话异常报错
     * 
     * @param sessionId
     * @param error
     */
    public void onError(String sessionId, Throwable error) {
        log.error("WebSocket error on session {}: {}", sessionId, error.getMessage());
    }

    // 绑定用户
    @Override
    public void bindUser(Long userId, String sessionId) {
        if (userId == null || sessionId == null) {
            log.warn("bindUser called with null params: userId={}, sessionId={}", userId, sessionId);
            return;
        }
        try {
            String oldSessionId = userSessionMap.put(userId, sessionId);
            if (oldSessionId != null && !oldSessionId.equals(sessionId)) {
                WsSession oldSession = sessions.remove(oldSessionId);
                if (oldSession != null) {
                    log.info("Closing old session {} for userId={} (replaced by {})",
                            oldSessionId, userId, sessionId);
                    oldSession.close();
                }
            }
        } catch (Exception e) {
            log.error("Error binding userId={} to session={}: {}", userId, sessionId, e.getMessage(), e);
        }
    }

    // 解绑用户
    @Override
    public void unbindUser(Long userId) {
        userSessionMap.remove(userId);
    }

    /**
     * 检查是否为文本帧
     * 指定{}为开始以及结尾字符（因为是基于JSON传输）
     * 
     * @param payload
     * @return
     */
    private boolean isTextFrame(byte[] payload) {
        return payload.length > 0 && payload[0] == '{' && payload[payload.length - 1] == '}';
    }
}
