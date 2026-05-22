package com.miniim.transport.websocket;

import com.miniim.transport.MessageListener;
import com.miniim.transport.Session;
import com.miniim.transport.TransportServer;
import com.miniim.transport.TransportType;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;

import java.io.IOException;
import java.nio.ByteBuffer;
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

    @Override
    public CompletableFuture<Void> sendTo(String sessionId, byte[] payload) {
        WsSession session = sessions.get(sessionId);
        if (session == null || !session.isActive()) {
            return CompletableFuture.failedFuture(
                    new TransportException("Session not found: " + sessionId));
        }

        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            WebSocketMessage<?> message;
            if (isTextFrame(payload)) {
                message = new TextMessage(new String(payload));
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

    @Override
    public CompletableFuture<Void> sendToUser(Long userId, byte[] payload) {
        String sessionId = userSessionMap.get(userId);
        if (sessionId == null) {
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

    public void onConnectionOpened(org.springframework.web.socket.WebSocketSession nativeSession) {
        WsSession session = new WsSession(nativeSession);
        sessions.put(session.getSessionId(), session);
        log.debug("WebSocket connected: {}", session.getSessionId());
    }

    public void onConnectionClosed(String sessionId, CloseStatus status) {
        WsSession session = sessions.remove(sessionId);
        if (session != null && session.isAuthenticated()) {
            userSessionMap.remove(session.getUserId());
        }
        log.debug("WebSocket disconnected: {} (status={})", sessionId, status);
    }

    public void onMessage(String sessionId, WebSocketMessage<?> message) {
        if (messageListener == null) return;

        WsSession session = sessions.get(sessionId);
        if (session == null) return;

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

    public void onError(String sessionId, Throwable error) {
        log.error("WebSocket error on session {}: {}", sessionId, error.getMessage());
    }

    @Override
    public void bindUser(Long userId, String sessionId) {
        userSessionMap.put(userId, sessionId);
    }

    @Override
    public void unbindUser(Long userId) {
        userSessionMap.remove(userId);
    }

    private boolean isTextFrame(byte[] payload) {
        return payload.length > 0 && payload[0] == '{';
    }
}
