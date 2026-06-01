package com.miniim.gateway;

import com.miniim.codec.MessageCodec;
import com.miniim.common.Constants;
import com.miniim.common.trace.MessageTracer;
import com.miniim.message.service.MessageService;
import com.miniim.protocol.ImMessage;
import com.miniim.protocol.MessageType;
import com.miniim.registry.ServiceRegistry;
import com.miniim.router.MessageRouter;
import com.miniim.transport.MessageListener;
import com.miniim.transport.Session;
import com.miniim.transport.TransportServer;
import com.miniim.user.service.UserService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * IM 网关核心 — 负责连接生命周期管理、消息接收分发、心跳处理。
 * 只依赖 API 接口，不依赖任何具体实现。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ImGatewayServer implements MessageListener {

    private final TransportServer transportServer;
    private final MessageCodec messageCodec;
    private final MessageRouter messageRouter;
    private final ServiceRegistry serviceRegistry;
    private final UserService userService;
    private final MessageService messageService;
    private final MessageTracer messageTracer;

    @PostConstruct
    public void init() {
        transportServer.setMessageListener(this);
        transportServer.start();

        // 注册消息路由接收器（分布式模式下接收其他节点路由来的消息）
        messageRouter.registerReceiver(this::onRoutedMessage);

        log.info("IM Gateway started — transport={}, router={}",
                transportServer.getType(), messageRouter.getMode());
    }

    @PreDestroy
    public void destroy() {
        transportServer.shutdown();
    }

    /**
     * 收到 Transport 层的原始字节回调。
     */
    @Override
    public void onMessage(Session session, byte[] payload) {
        try {
            ImMessage message = messageCodec.decode(session, payload);
            handleMessage(session, message);
        } catch (Exception e) {
            log.error("Failed to handle message from session {}: {}", session.getSessionId(), e.getMessage(), e);
        }
    }

    /**
     * 处理解码后的消息。
     */
    private void handleMessage(Session session, ImMessage message) {
        MessageType type = message.getType();

        log.info("Received message: type={}, msgId={}, session={}", type, message.getMsgId(), session.getSessionId());

        switch (type) {
            case AUTH -> handleAuth(session, message);
            case CHAT -> handleChat(session, message);
            case PING -> handlePing(session);
            default -> log.warn("Unknown message type: {}", type);
        }
    }

    /**
     * 鉴权处理：验证 JWT，绑定 userId。
     * 鉴权应该在建立连接之前处理，避免后续重复鉴权
     *连接建立之后再推送消息
     */
    private void handleAuth(Session session, ImMessage message) {
        log.debug("Processing AUTH: session={}, content={}",
                session.getSessionId(),
                message.getContent() != null
                        ? message.getContent().substring(0, Math.min(20, message.getContent().length())) + "..."
                        : "null");
        try {
            Long userId = userService.getUserIdFromToken(message.getContent());
            if (userId == null) {
                sendError(session, "auth_failed", "Invalid token");
                session.close();
                return;
            }
            //还没绑定呢，sessionUserId为null
            // if(session.getUserId() != userId) {
            //     sendError(session, "auth_failed", "user id not match session id");
            //     session.close();
            //     return;
            // }
            session.setAuthenticated(userId);
            transportServer.bindUser(userId, session.getSessionId());
            //这里最好不直接用mysql做在线状态更新，因为mysql的写入性能会下降
            //异步批量写redis，避免阻塞主线程，此业务不强要求实时一致
            userService.setOnline(userId, "local");

            // 发送 ACK
            sendAck(session, message.getMsgId());

            // 推送离线消息
            //这里需要作为异步操作，因为推送离线消息可能会阻塞主线程
            //这个异步可能写的不太对,我没写过这种类型的异步
            CompletableFuture.runAsync(() -> pushOfflineMessages(session, userId));

            log.info("User authenticated: userId={}, session={}", userId, session.getSessionId());
        } catch (Exception e) {
            log.error("Auth error for session {}", session.getSessionId(), e);
            sendError(session, "auth_error", e.getMessage());
            session.close();
        }
        //每次finally那后面的消息怎么发，本来建立一次连接做长期使用的
        // finally {
        //     session.close();
        // }
    }

    /**
     * 聊天消息处理：落库 → ACK → 路由。
     */
    private void handleChat(Session session, ImMessage message) {
        if (!session.isAuthenticated()) {
            sendError(session, "not_authenticated", "Please authenticate first");
            return;
        }

        message.setFromUid(session.getUserId());
        message.setSessionKey(ImMessage.buildSessionKey(message.getFromUid(), message.getToUid()));
        message.setTimestamp(System.currentTimeMillis());

        String msgId = message.getMsgId();
        log.info("[TRACE] handleChat: 当前位置=ImGatewayServer, msgId={}, fromUid={}, toUid={}, sessionKey={}, 接下来=MessageService.persist() 持久化",
                msgId, message.getFromUid(), message.getToUid(), message.getSessionKey());

        // 追踪：解码完成 + 元数据
        messageTracer.recordDecoded(msgId, message.getFromUid(), message.getToUid());
        messageTracer.record(msgId, "AUTH_CHECKED", "ImGatewayServer", "userId=" + session.getUserId());
        messageTracer.record(msgId, "ENRICHED", "ImGatewayServer", "sessionKey=" + message.getSessionKey());

        try {
            // 1. 持久化并分配 seqId
            ImMessage persisted = messageService.persist(message);
            messageTracer.record(msgId, "PERSISTED", "ImGatewayServer", "seqId=" + persisted.getSeqId());
            log.info("[TRACE] handleChat: 当前位置=ImGatewayServer, msgId={}, 持久化完成, seqId={}, 接下来=sendAck() 返回ACK给发送方",
                    msgId, persisted.getSeqId());

            // 2. 立即 ACK（含 seqId）
            sendAck(session, persisted.getMsgId());
            messageTracer.record(msgId, "ACK_SENT", "ImGatewayServer", "");
            log.info("[TRACE] handleChat: 当前位置=ImGatewayServer, msgId={}, ACK已发送给发送方, 接下来=MessageRouter.route() 路由到接收方",
                    msgId);

            // 3. 通过 Router 路由到目标用户
            messageRouter.route(persisted)
                    .thenAccept(result -> {
                        if (result.isSuccess()) {
                            log.info("[TRACE] handleChat.route: 当前位置=ImGatewayServer(route回调), msgId={}, 路由成功, 接收方toUid={} 已在DirectMessageRouter中被回调onRoutedMessage",
                                    msgId, persisted.getToUid());
                        } else {
                            messageTracer.record(msgId, "FAILED", "MessageRouter", result.getDetail());
                            log.warn("[TRACE] handleChat.route: 当前位置=ImGatewayServer(route回调), msgId={}, 路由失败: {}",
                                    msgId, result.getDetail());
                        }
                    });
        } catch (Exception e) {
            messageTracer.record(msgId, "FAILED", "ImGatewayServer", e.getMessage());
            log.error("Failed to persist/route message msgId={}: {}", msgId, e.getMessage(), e);
            sendError(session, "msg_failed", "消息处理失败: " + e.getMessage());
        }
    }

    /**
     * 心跳处理。
     */
    private void handlePing(Session session) {
        session.setLastHeartbeat(System.currentTimeMillis());

        ImMessage pong = ImMessage.builder()
                .msgId("pong-" + System.currentTimeMillis())
                .type(MessageType.PONG)
                .timestamp(System.currentTimeMillis())
                .build();

        byte[] payload = messageCodec.encode(session, pong);
        transportServer.sendTo(session.getSessionId(), payload);
    }

    /**
     * 拉取离线/历史消息。
     */
    private void handlePull(Session session, ImMessage message) {
        if (!session.isAuthenticated()) {
            sendError(session, "not_authenticated", "Please authenticate first");
            return;
        }
        List<ImMessage> imMessages = messageService.handlePull(session, message);
        for (var imMsg : imMessages) {
            byte[] payload = messageCodec.encode(session, imMsg);
            transportServer.sendTo(session.getSessionId(), payload);
        }
        log.debug("Pushed {} messages to userId={}", imMessages.size(), session.getUserId());
    }

    /**
     * 收到其他节点路由来的消息，通过本节点 Transport 推送给目标用户。
     */
    private void onRoutedMessage(ImMessage message) {
        String msgId = message.getMsgId();
        Long toUid = message.getToUid();
        log.info("[TRACE] onRoutedMessage: 当前位置=ImGatewayServer, msgId={}, toUid={}, sessionKey={}, 接下来=MessageCodec.encode() 编码",
                msgId, toUid, message.getSessionKey());
        byte[] payload = messageCodec.encode(null, message);
        log.info("[TRACE] onRoutedMessage: 当前位置=ImGatewayServer, msgId={}, 编码完成, payload长度={}, 接下来=transportServer.sendToUser(toUid={})",
                msgId, payload.length, toUid);
        transportServer.sendToUser(toUid, payload)
                .thenAccept(v -> {
                    messageTracer.record(msgId, "DELIVERED_TO_USER", "WebSocketTransportServer",
                            "toUid=" + toUid);
                    log.info("[TRACE] onRoutedMessage: 当前位置=ImGatewayServer(sendToUser回调), msgId={}, toUid={}, sendToUser成功, 已提交到WebSocket发送, 接下来=浏览器收到后触发onmessage",
                            msgId, toUid);
                })
                .exceptionally(e -> {
                    messageTracer.record(msgId, "DELIVERED_TO_USER", "WebSocketTransportServer",
                            "toUid=" + toUid + " offline");
                    log.warn("[TRACE] onRoutedMessage: 当前位置=ImGatewayServer(sendToUser回调), msgId={}, toUid={}, sendToUser失败: {}",
                            msgId, toUid, e.getMessage());
                    return null;
                });
    }

    private void pushOfflineMessages(Session session, Long userId) {
        try {
            var messages = messageService.pullOffline(userId);
            long maxSeqId = 0;
            for (var msg : messages) {
                ImMessage imMsg = ImMessage.builder()
                        .msgId(msg.getMsgId())
                        .fromUid(msg.getFromUid())
                        .toUid(msg.getToUid())
                        .seqId(msg.getSeqId())
                        .sessionKey(msg.getSessionKey())
                        .content(msg.getContent())
                        .type(MessageType.CHAT)
                        .timestamp(System.currentTimeMillis())
                        .build();

                byte[] payload = messageCodec.encode(session, imMsg);
                transportServer.sendTo(session.getSessionId(), payload);

                if (msg.getSeqId() != null && msg.getSeqId() > maxSeqId) {
                    maxSeqId = msg.getSeqId();
                }
            }

            // 批量标记已读：只标记本次推送的 maxSeqId 以内的未读消息
            if (maxSeqId > 0) {
                messageService.markReadUpTo(userId, maxSeqId);
            }

            log.info("Pushed {} offline messages to userId={}", messages.size(), userId);
        } catch (Exception e) {
            log.error("Error pushing offline messages for userId={}: {}", userId, e.getMessage(), e);
        }
    }

    /**
     * 异步发送 ACK 消息给会话。
     */
    private void sendAck(Session session, String msgId) {
        ImMessage ack = ImMessage.builder()
                .msgId(msgId)
                .type(MessageType.ACK)
                .timestamp(System.currentTimeMillis())
                .build();
        byte[] payload = messageCodec.encode(session, ack);
        transportServer.sendTo(session.getSessionId(), payload);
    }
    /**
     * 发送错误消息给会话。
     */
    public void sendError(Session session, String code, String message) {
        ImMessage error = ImMessage.builder()
                .msgId("err-" + System.currentTimeMillis())
                .type(MessageType.SYSTEM)
                .content("{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}")
                .build();
        byte[] payload = messageCodec.encode(session, error);
        transportServer.sendTo(session.getSessionId(), payload);
    }

    public Collection<Session> getActiveSessions() {
        return transportServer.getActiveSessions();
    }
}
