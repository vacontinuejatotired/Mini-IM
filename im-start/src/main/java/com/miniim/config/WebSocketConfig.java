package com.miniim.config;

import com.miniim.transport.websocket.WebSocketTransportServer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Slf4j
@Configuration
@EnableWebSocket
@RequiredArgsConstructor
@DependsOn("imGatewayServer")
@ConditionalOnProperty(name = "im.transport.type", havingValue = "websocket", matchIfMissing = true)
public class WebSocketConfig implements WebSocketConfigurer {

    private final WebSocketTransportServer transportServer;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(new ImWebSocketHandler(), "/ws")
                .setAllowedOrigins("*");
        log.info("WebSocket endpoint registered at /ws");
    }

    private class ImWebSocketHandler extends TextWebSocketHandler {

        @Override
        public void afterConnectionEstablished(WebSocketSession session) {
            transportServer.onConnectionOpened(session);
        }

        @Override
        protected void handleTextMessage(WebSocketSession session, TextMessage message) {
            transportServer.onMessage(session.getId(), message);
        }

        @Override
        public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
            transportServer.onConnectionClosed(session.getId(), status);
        }

        @Override
        public void handleTransportError(WebSocketSession session, Throwable exception) {
            log.error("[WS] Transport error: sessionId={}, error={}", session.getId(), exception.getMessage(), exception);
            transportServer.onError(session.getId(), exception);
        }

        @Override
        protected void handlePongMessage(WebSocketSession session, org.springframework.web.socket.PongMessage message) {
            // 浏览器 WebSocket 层级的 PONG，不需要处理，但需要消费防止异常
        }
    }
}