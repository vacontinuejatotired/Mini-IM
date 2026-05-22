package com.miniim.transport.websocket;

import com.miniim.transport.Session;
import lombok.Getter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class WsSession implements Session {

    @Getter
    private final String sessionId;

    @Getter
    private Long userId;

    @Getter
    private boolean authenticated;

    private final org.springframework.web.socket.WebSocketSession nativeSession;
    private final Map<String, Object> attributes = new ConcurrentHashMap<>();

    public WsSession(org.springframework.web.socket.WebSocketSession nativeSession) {
        this.nativeSession = nativeSession;
        this.sessionId = nativeSession.getId();
    }

    public org.springframework.web.socket.WebSocketSession getNativeSession() {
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
