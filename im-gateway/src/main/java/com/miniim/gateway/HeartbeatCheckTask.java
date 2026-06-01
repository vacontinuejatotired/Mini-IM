package com.miniim.gateway;

import com.miniim.common.Constants;
import com.miniim.transport.Session;
import com.miniim.transport.TransportServer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Collection;

/**
 * 心跳超时检测任务 — 异步定时扫描僵死连接。
 *
 * <p>每 30 秒扫描一次活跃 session，关闭超过 HEARTBEAT_TIMEOUT(90s) 未心跳的 session。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HeartbeatCheckTask {

    private final TransportServer transportServer;

    @Async
    @Scheduled(fixedRate = 30000)
    public void checkHeartbeats() {
        Collection<Session> activeSessions = transportServer.getActiveSessions();
        long now = System.currentTimeMillis();
        long timeoutMs = Constants.HEARTBEAT_TIMEOUT * 1000L;

        for (Session session : activeSessions) {
            if (session.isAuthenticated()) {
                long idle = now - session.getLastHeartbeat();
                if (idle > timeoutMs) {
                    log.warn("Heartbeat timeout: closing session {} (userId={}, idle={}ms, timeout={}ms)",
                            session.getSessionId(), session.getUserId(), idle, timeoutMs);
                    session.close();
                }
            }
        }
    }
}
