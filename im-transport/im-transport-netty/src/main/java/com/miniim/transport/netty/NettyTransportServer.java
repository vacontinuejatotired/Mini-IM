package com.miniim.transport.netty;

import com.miniim.transport.MessageListener;
import com.miniim.transport.Session;
import com.miniim.transport.TransportServer;
import com.miniim.transport.TransportType;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelId;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.LengthFieldPrepender;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Netty 传输层实现（骨架）。
 * 使用 LengthFieldBased 帧协议：4 字节长度前缀 + 数据体。
 */
@Slf4j
public class NettyTransportServer implements TransportServer {

    // 会话管理
    private final Map<String, NettySession> sessions = new ConcurrentHashMap<>();
    // 用户会话映射
    private final Map<Long, String> userSessionMap = new ConcurrentHashMap<>();
    // 通道 ID 会话话 ID 映射
    private final Map<ChannelId, String> channelToSessionId = new ConcurrentHashMap<>();

    private MessageListener messageListener;
    private NioEventLoopGroup bossGroup;
    private NioEventLoopGroup workerGroup;
    private ChannelFuture serverChannel;
    private volatile boolean running;

    private final int port;
    private final int bossThreads;
    private final int workerThreads;

    public NettyTransportServer() {
        this(9090, 1, 4);
    }

    public NettyTransportServer(int port, int bossThreads, int workerThreads) {
        this.port = port;
        this.bossThreads = bossThreads;
        this.workerThreads = workerThreads;
    }

    @Override
    public TransportType getType() {
        return TransportType.NETTY;
    }

    @Override
    public void start() throws TransportException {
        bossGroup = new NioEventLoopGroup(bossThreads);
        workerGroup = new NioEventLoopGroup(workerThreads);

        try {
            ServerBootstrap bootstrap = new ServerBootstrap();
            bootstrap.group(bossGroup, workerGroup)
                    .channel(NioServerSocketChannel.class)
                    .option(ChannelOption.SO_BACKLOG, 1024)
                    .childOption(ChannelOption.SO_KEEPALIVE, true)
                    .childOption(ChannelOption.TCP_NODELAY, true)
                    .childHandler(new ChannelInitializer<NioSocketChannel>() {
                        @Override
                        protected void initChannel(NioSocketChannel ch) {
                            ChannelPipeline pipeline = ch.pipeline();
                            // 帧解码器：4 字节长度前缀，最大 64KB
                            pipeline.addLast(new LengthFieldBasedFrameDecoder(65536, 0, 4, 0, 4));
                            pipeline.addLast(new LengthFieldPrepender(4));
                            pipeline.addLast(new ImServerHandler());
                        }
                    });

            serverChannel = bootstrap.bind(port).sync();
            running = true;
            log.info("Netty transport server started on port {}", port);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TransportException("Netty server start interrupted", e);
        }
    }

    @Override
    public void shutdown() throws TransportException {
        running = false;
        try {
            if (serverChannel != null) {
                serverChannel.channel().close().sync();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            if (bossGroup != null) bossGroup.shutdownGracefully();
            if (workerGroup != null) workerGroup.shutdownGracefully();
        }
        sessions.clear();
        userSessionMap.clear();
        log.info("Netty transport server shutdown");
    }

    @Override
    public void setMessageListener(MessageListener listener) {
        this.messageListener = listener;
    }

    @Override
    public CompletableFuture<Void> sendTo(String sessionId, byte[] payload) {
        NettySession session = sessions.get(sessionId);
        if (session == null || !session.isActive()) {
            return CompletableFuture.failedFuture(
                    new TransportException("Session not found: " + sessionId));
        }

        CompletableFuture<Void> future = new CompletableFuture<>();
        ByteBuf buf = session.getChannel().alloc().buffer(payload.length);
        buf.writeBytes(payload);
        session.getChannel().writeAndFlush(buf).addListener(f -> {
            if (f.isSuccess()) {
                future.complete(null);
            } else {
                future.completeExceptionally(new TransportException("Send failed", f.cause()));
            }
        });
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

    // ---- Internal handler ----

    @io.netty.channel.ChannelHandler.Sharable
    private class ImServerHandler extends SimpleChannelInboundHandler<ByteBuf> {

        @Override
        public void channelActive(ChannelHandlerContext ctx) {
            String sessionId = UUID.randomUUID().toString().replace("-", "");
            NettySession session = new NettySession(sessionId, ctx.channel());
            sessions.put(sessionId, session);
            channelToSessionId.put(ctx.channel().id(), sessionId);
            log.debug("Netty connected: {}", sessionId);
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
            String sessionId = channelToSessionId.remove(ctx.channel().id());
            if (sessionId != null) {
                NettySession session = sessions.remove(sessionId);
                // 可能已被 bindUser() 的 sessions.remove() 提前移除
                if (session != null && session.isAuthenticated()) {
                    // 只有当前 session 仍是用户的最新映射时才清理
                    String currentSessionId = userSessionMap.get(session.getUserId());
                    if (sessionId.equals(currentSessionId)) {
                        userSessionMap.remove(session.getUserId());
                    }
                }
                log.debug("Netty disconnected: {}", sessionId);
            }
        }

        @Override
        protected void channelRead0(ChannelHandlerContext ctx, ByteBuf buf) {
            if (messageListener == null) return;

            String sessionId = channelToSessionId.get(ctx.channel().id());
            if (sessionId == null) return;

            byte[] payload = new byte[buf.readableBytes()];
            buf.readBytes(payload);

            NettySession session = sessions.get(sessionId);
            if (session != null) {
                messageListener.onMessage(session, payload);
            }
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            log.error("Netty error on channel {}: {}", ctx.channel().id(), cause.getMessage());
            ctx.close();
        }
    }

    @Override
    public void bindUser(Long userId, String sessionId) {
        if (userId == null || sessionId == null) {
            log.warn("bindUser called with null params: userId={}, sessionId={}", userId, sessionId);
            return;
        }
        try {
            String oldSessionId = userSessionMap.put(userId, sessionId);
            if (oldSessionId != null && !oldSessionId.equals(sessionId)) {
                NettySession oldSession = sessions.remove(oldSessionId);
                if (oldSession != null) {
                    log.info("Closing old Netty session {} for userId={} (replaced by {})",
                            oldSessionId, userId, sessionId);
                    oldSession.close();
                }
            }
        } catch (Exception e) {
            log.error("Error binding userId={} to session={}: {}", userId, sessionId, e.getMessage(), e);
        }
    }

    @Override
    public void unbindUser(Long userId) {
        userSessionMap.remove(userId);
    }
}
