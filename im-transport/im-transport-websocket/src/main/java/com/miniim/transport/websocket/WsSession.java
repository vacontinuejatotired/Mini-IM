package com.miniim.transport.websocket;

import com.miniim.transport.Session;
import lombok.Getter;
import org.springframework.web.socket.WebSocketSession;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 原生 WebSocketSession 包含连接元数据（如 URI、headers、协议等）
 * 这里封装了会话ID、用户ID、认证状态等上下文信息，方便后续业务逻辑处理。
 */
public class WsSession implements Session {

    @Getter
    // 会话ID
    private final String sessionId;

    @Getter
    // 用户ID
    private Long userId;

    @Getter
    // 是否认证成功
    private boolean authenticated;
    // 原始会话对象
    private final WebSocketSession nativeSession;
    
    // 会话临时变量，用于存储业务逻辑需要的额外信息
    private final Map<String, Object> attributes = new ConcurrentHashMap<>();

    public WsSession(WebSocketSession nativeSession) {
        this.nativeSession = nativeSession;
        this.sessionId = nativeSession.getId();
    }

    public WebSocketSession getNativeSession() {
        return nativeSession;
    }

    @Override
    public void setAuthenticated(Long userId) {
        this.userId = userId;
        this.authenticated = true;
    }

    @Override
    public Map<String, Object> getAttributes() {
        return attributes;
    }

    @Override
    public boolean isActive() {
        return nativeSession.isOpen();
    }

    @Override
    public void close() {
        try {
            nativeSession.close();
        } catch (IOException ignored) {
        }
    }
}
