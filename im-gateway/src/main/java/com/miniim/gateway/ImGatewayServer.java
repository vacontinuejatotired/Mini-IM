package com.miniim.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniim.codec.MessageCodec;
import com.miniim.common.async.AsyncTaskQueue;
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
import java.util.List;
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
    private final ObjectMapper objectMapper;
    private final AsyncTaskQueue taskQueue;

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
     * Transport 层会话关闭回调 — 标记用户离线。
     */
    @Override
    public void onSessionClosed(Session session) {
        Long userId = session.getUserId();
        if (userId != null) {
            userService.setOffline(userId);
            log.info("User offline: userId={}, session={}", userId, session.getSessionId());
        }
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
            //
            case CHAT -> handleChat(session, message);
            //
            case PING -> handlePing(session);
            //拉消息需要异步处理，因为拉消息可能会阻塞主线程，此业务不强要求实时一致
            //怎么不扔到MessageService异步处理
            case PULL -> handlePull(session, message);
            case READ -> handleRead(session, message);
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

        // 追踪：解码完成 + 元数据
        messageTracer.recordDecoded(msgId, message.getFromUid(), message.getToUid());
        messageTracer.record(msgId, "鉴权通过", "ImGatewayServer", "userId=" + session.getUserId());
        messageTracer.record(msgId, "元数据补充", "ImGatewayServer", "会话=" + message.getSessionKey()
                + " from=" + message.getFromUid() + " to=" + message.getToUid());

        // 追踪消息内容（截取前500字符）
        String contentPreview = message.getContent();
        if (contentPreview != null && contentPreview.length() > 500) {
            contentPreview = contentPreview.substring(0, 500) + "...";
        }
        messageTracer.record(msgId, "消息内容", "ImGatewayServer", contentPreview);

        try {
            // 1. 持久化并分配 seqId
            ImMessage persisted = messageService.persist(message);
            messageTracer.record(msgId, "已持久化", "ImGatewayServer", "seqId=" + persisted.getSeqId()
                    + " 会话=" + persisted.getSessionKey());

            // 2. 立即 ACK（含 seqId）
            sendAck(session, persisted.getMsgId());
            messageTracer.record(msgId, "已发送ACK", "ImGatewayServer", "回复给发送方 msgId=" + persisted.getMsgId());

            // 3. 通过 Router 路由到目标用户
            messageRouter.route(persisted)
                    .thenAccept(result -> {
                        if (result.isSuccess()) {
                        } else {
                            messageTracer.record(msgId, "路由失败", "MessageRouter", result.getDetail());
                        }
                    });
        } catch (Exception e) {
            messageTracer.record(msgId, "处理失败", "ImGatewayServer", e.getMessage());
            log.error("Failed to persist/route message msgId={}: {}", msgId, e.getMessage(), e);
            sendError(session, "msg_failed", "消息处理失败: " + e.getMessage());
        }
    }

    /**
     * 心跳处理。
     */
    private void handlePing(Session session) {
        //TODO需要重构  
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
        //TODO 在网关层不允许同步拉取历史消息，应该异步拉取信息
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
     * 处理已读回执：异步标记已读 → 清除未读数 → 转发 READ 通知给原发送方。
     * <p>
     * READ 消息格式：
     * <pre>
     * {
     *   "type": "READ",
     *   "fromUid": B（当前用户，已读方）,
     *   "toUid": A（原发送方）,
     *   "content": "{\"sessionKey\":\"min_max\",\"seqId\":42}"
     * }
     * </pre>
     */
    private void handleRead(Session session, ImMessage message) {
        if (!session.isAuthenticated()) {
            sendError(session, "not_authenticated", "Please authenticate first");
            return;
        }

        Long readerId = session.getUserId();  // B，已读方
        Long senderId = message.getToUid();   // A，原发送方

        String content = message.getContent();
        if (content == null || content.isBlank()) {
            log.warn("handleRead: 空 content, readerId={}", readerId);
            return;
        }

        // 异步处理：不阻塞网关线程
        String msgId = message.getMsgId();
        taskQueue.publish("read_receipt", () -> {
            try {
                com.fasterxml.jackson.databind.JsonNode node = objectMapper.readTree(content);
                long seqId = node.has("seqId") ? node.get("seqId").asLong() : 0;

                messageTracer.record(msgId, "已读开始", "ImGatewayServer",
                        "readerId=" + readerId + " senderId=" + senderId + " seqId=" + seqId);

                if (seqId > 0) {
                    // 1. 标记已读（幂等，WHERE seq_id <= maxSeqId）
                    messageService.markReadUpTo(readerId, seqId);
                    messageTracer.record(msgId, "已读标记", "ImGatewayServer",
                            "readerId=" + readerId + " upToSeqId=" + seqId);
                    log.info("Marked messages as read: readerId={}, upToSeqId={}", readerId, seqId);

                    // 1.5 在原始 CHAT 消息的追踪中追加"对方已读"事件（Trace 调试用）
                    try {
                        long min = Math.min(readerId, senderId);
                        long max = Math.max(readerId, senderId);
                        String sessionKey = min + "_" + max;
                        List<String> affectedMsgIds = messageService.getReadAffectedMsgIds(
                                sessionKey, seqId, senderId);
                        for (String affectedMsgId : affectedMsgIds) {
                            messageTracer.record(affectedMsgId, "对方已读", "ImGatewayServer",
                                    "readerId=" + readerId + " upToSeqId=" + seqId);
                        }
                    } catch (Exception ex) {
                        log.warn("Failed to record read trace on chat messages", ex);
                    }
                }

                // 2. 清除未读数（Redis）
                messageService.clearUnread(readerId, senderId);
                messageTracer.record(msgId, "未读清除", "ImGatewayServer",
                        "readerId=" + readerId + " senderId=" + senderId);

                // 3. 转发 READ 通知给原发送方 A
                message.setFromUid(readerId);
                messageRouter.route(message);
                messageTracer.record(msgId, "已读转发", "ImGatewayServer",
                        "senderId=" + senderId + " targetSeqId=" + seqId);

                log.info("Read receipt processed: readerId={}, senderId={}, seqId={}", readerId, senderId, seqId);
            } catch (Exception e) {
                messageTracer.record(msgId, "已读处理失败", "ImGatewayServer",
                        "readerId=" + readerId + " error=" + e.getMessage());
                log.error("Failed to process read receipt: readerId={}, senderId={}", readerId, senderId, e);
            }
        });
    }

    /**
     * 收到其他节点路由来的消息，通过本节点 Transport 推送给目标用户。
     * 支持 CHAT、READ 等任意消息类型。
     */
    private void onRoutedMessage(ImMessage message) {
        String msgId = message.getMsgId();
        Long toUid = message.getToUid();
        byte[] payload = messageCodec.encode(null, message);
        transportServer.sendToUser(toUid, payload)
                .thenAccept(v -> {
                    messageTracer.record(msgId, "已投递", "WebSocketTransportServer",
                            "发给 toUid=" + toUid);
                })
                .exceptionally(e -> {
                    messageTracer.record(msgId, "投递失败", "WebSocketTransportServer",
                            "接收方 toUid=" + toUid + " 离线");
                    return null;
                });
    }

    private void pushOfflineMessages(Session session, Long userId) {
        try {
            var messages = messageService.pullOffline(userId);
            for (var msg : messages) {
                ImMessage imMsg = MessageService.toImMessage(msg);

                byte[] payload = messageCodec.encode(session, imMsg);
                transportServer.sendTo(session.getSessionId(), payload);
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
