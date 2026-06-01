package com.miniim.transport.websocket;

import com.miniim.transport.Session;
import org.springframework.web.socket.WebSocketSession;
import java.io.IOException;

/**
 * 原生 WebSocketSession 包含连接元数据（如 URI、headers、协议等）
 * 这里封装了会话ID、用户ID、认证状态等上下文信息，方便后续业务逻辑处理。
 */
public class WsSession extends Session {

    private final WebSocketSession nativeSession;

    public WsSession(WebSocketSession nativeSession) {
        super(nativeSession.getId());
        this.nativeSession = nativeSession;
    }

    public WebSocketSession getNativeSession() {
        return nativeSession;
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