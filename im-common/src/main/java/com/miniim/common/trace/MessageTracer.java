package com.miniim.common.trace;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * 消息追踪器 — 记录消息在各处理阶段的流转状态。
 *
 * <p>设计要点：
 * <ul>
 *   <li>使用 Redis List 存储追踪事件，TTL 5 分钟自动清理</li>
 *   <li>跨实例共享，分布式部署下可用任意节点查询</li>
 *   <li>Redis 不可用时降级到本地环形缓冲区（最多 1000 条）</li>
 *   <li>查询时懒检测超时状态（超过 60 秒未到终态 → TIMEOUT）</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MessageTracer {

    private final RedisTemplate<String, Object> redisTemplate;

    /** Redis key 前缀：追踪事件列表 */
    private static final String TRACE_PREFIX = "im:trace:";

    /** Redis key 前缀：追踪元数据 Hash（fromUid, toUid） */
    private static final String TRACE_META_PREFIX = "im:trace-meta:";

    /** 追踪数据存活时间（秒）。当前为 1 小时。
     * ⚠️ 超过此时间后追踪数据在 Redis 中自动过期，
     * GET /api/trace/{msgId} 将返回 404 "未找到消息追踪数据"。
     * 如需延长可调大此值，但注意 Redis 内存占用会随之增长。 */
    private static final int TRACE_TTL_SEC = 3600;

    /** 单条 Trace 最大事件数 */
    private static final int MAX_EVENTS_PER_TRACE = 100;

    /** 本地环形缓冲区最大条目数（Redis 降级时使用） */
    private static final int LOCAL_BUFFER_MAX = 1000;

    /** 超时阈值（毫秒） */
    private static final long TIMEOUT_THRESHOLD_MS = 60_000L;

    /** 终端状态 — 到达这些状态后不再追加超时标记 */
    private static final Set<String> TERMINAL_STATES = Set.of("已投递", "投递失败", "处理失败", "路由失败", "超时");

    /** Redis 是否可用 */
    private final AtomicBoolean redisAvailable = new AtomicBoolean(true);

    /** 本地环形缓冲区（Redis 降级时使用） */
    private final ConcurrentLinkedDeque<LocalTraceEntry> localBuffer = new ConcurrentLinkedDeque<>();

    /** 本地活跃追踪索引（msgId → 最后更新时间戳），用于超时扫描 */
    private final ConcurrentHashMap<String, Long> activeTraces = new ConcurrentHashMap<>();

    /** 超时扫描线程池 */
    private ScheduledExecutorService scheduler;

    // ─────────────────────────────────────────────────────────
    // 内部结构
    // ─────────────────────────────────────────────────────────

    /** 降级时本地存储的追踪条目 */
    private record LocalTraceEntry(String msgId, TraceEvent event) {}

    // ─────────────────────────────────────────────────────────
    // 生命周期
    // ─────────────────────────────────────────────────────────

    @PostConstruct
    public void init() {
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "msg-trace-timeout-scanner");
            t.setDaemon(true);
            return t;
        });
        scheduler.scheduleAtFixedRate(this::scanTimeout, 30, 30, TimeUnit.SECONDS);
        log.info("MessageTracer initialized");
    }

    @PreDestroy
    public void destroy() {
        if (scheduler != null) {
            scheduler.shutdown();
        }
    }

    // ─────────────────────────────────────────────────────────
    // 核心 API
    // ─────────────────────────────────────────────────────────

    /**
     * 记录追踪事件。
     *
     * @param msgId     消息 ID
     * @param state     阶段名称
     * @param component 处理组件
     * @param detail    附加描述
     */
    public void record(String msgId, String state, String component, String detail) {
        TraceEvent event = TraceEvent.builder()
                .state(state)
                .timestamp(System.currentTimeMillis())
                .component(component)
                .detail(detail)
                .build();

        // 更新活跃索引
        activeTraces.put(msgId, event.getTimestamp());

        if (!redisAvailable.get()) {
            writeToLocalBuffer(msgId, event);
            return;
        }

        try {
            String key = TRACE_PREFIX + msgId;
            Long len = redisTemplate.opsForList().rightPush(key, event);
            redisTemplate.expire(key, TRACE_TTL_SEC, TimeUnit.SECONDS);

            // 超出上限时从左端弹出
            if (len != null && len > MAX_EVENTS_PER_TRACE) {
                redisTemplate.opsForList().leftPop(key);
            }
        } catch (RedisConnectionFailureException e) {
            redisAvailable.set(false);
            log.warn("Redis unavailable, falling back to local buffer for trace", e);
            writeToLocalBuffer(msgId, event);
        } catch (Exception e) {
            log.warn("Failed to record trace event: msgId={}, state={}", msgId, state, e);
        }
    }

    /**
     * 记录 DECODED 事件并同时写入消息元数据（fromUid, toUid）。
     * 在 Gateway 解码消息后调用一次。
     */
    public void recordDecoded(String msgId, Long fromUid, Long toUid) {
        record(msgId, "解码完成", "ImGatewayServer", "from=" + fromUid + " to=" + toUid + " type=CHAT");

        if (!redisAvailable.get()) {
            return;
        }

        try {
            String metaKey = TRACE_META_PREFIX + msgId;
            redisTemplate.opsForHash().putAll(metaKey, Map.of(
                    "fromUid", String.valueOf(fromUid),
                    "toUid", String.valueOf(toUid)
            ));
            redisTemplate.expire(metaKey, TRACE_TTL_SEC, TimeUnit.SECONDS);
        } catch (RedisConnectionFailureException e) {
            redisAvailable.set(false);
            log.warn("Redis unavailable, trace meta not stored", e);
        } catch (Exception e) {
            log.warn("Failed to store trace meta: msgId={}", msgId, e);
        }
    }

    /**
     * 获取消息的完整追踪信息。
     *
     * @param msgId 消息 ID
     * @return TraceResult，如果不存在返回 null
     */
    public TraceResult getTrace(String msgId) {
        // 优先从 Redis 读取
        if (redisAvailable.get()) {
            try {
                String key = TRACE_PREFIX + msgId;
                String metaKey = TRACE_META_PREFIX + msgId;

                @SuppressWarnings("unchecked")
                List<Object> rawEvents = redisTemplate.opsForList().range(key, 0, -1);
                if (rawEvents == null || rawEvents.isEmpty()) {
                    return null;
                }

                List<TraceEvent> events = rawEvents.stream()
                        .map(obj -> (TraceEvent) obj)
                        .collect(Collectors.toList());

                // 读取元数据
                Map<Object, Object> meta = redisTemplate.opsForHash().entries(metaKey);
                Long fromUid = meta.containsKey("fromUid")
                        ? Long.parseLong((String) meta.get("fromUid")) : null;
                Long toUid = meta.containsKey("toUid")
                        ? Long.parseLong((String) meta.get("toUid")) : null;

                // 懒惰超时检测
                maybeAppendTimeout(msgId, events);

                return buildResult(msgId, fromUid, toUid, events);

            } catch (RedisConnectionFailureException e) {
                redisAvailable.set(false);
                log.warn("Redis unavailable during trace read, trying local buffer", e);
                // fall through to local buffer
            } catch (Exception e) {
                log.warn("Failed to read trace: msgId={}", msgId, e);
                return null;
            }
        }

        // 降级：从本地缓冲区读取
        return readFromLocalBuffer(msgId);
    }

    /**
     * 获取当前活跃追踪的 msgId 集合（用于超时扫描）。
     */
    public Set<String> getActiveTraceIds() {
        return activeTraces.keySet();
    }

    // ─────────────────────────────────────────────────────────
    // 超时扫描
    // ─────────────────────────────────────────────────────────

    /**
     * 定时扫描活跃追踪，将超时未终态的消息标记为 TIMEOUT。
     */
    private void scanTimeout() {
        long now = System.currentTimeMillis();
        for (var entry : activeTraces.entrySet()) {
            if (now - entry.getValue() > TIMEOUT_THRESHOLD_MS) {
                record(entry.getKey(), "超时", "MessageTracer",
                        "超过 " + TIMEOUT_THRESHOLD_MS + "ms 未到达终态");
                activeTraces.remove(entry.getKey());
            }
        }
    }

    /**
     * 查询时懒惰检测：如果最后一个事件不是终态且已超时，追加 TIMEOUT。
     */
    private void maybeAppendTimeout(String msgId, List<TraceEvent> events) {
        if (events.isEmpty()) return;

        TraceEvent last = events.get(events.size() - 1);
        if (TERMINAL_STATES.contains(last.getState())) return;

        long now = System.currentTimeMillis();
        long firstTimestamp = events.get(0).getTimestamp();
        if (now - firstTimestamp > TIMEOUT_THRESHOLD_MS) {
            record(msgId, "超时", "MessageTracer",
                    "超过 " + TIMEOUT_THRESHOLD_MS + "ms - 懒检测");
            events.add(TraceEvent.builder()
                    .state("超时")
                    .timestamp(now)
                    .component("MessageTracer")
                    .detail("lazy detection")
                    .build());
            activeTraces.remove(msgId);
        }
    }

    // ─────────────────────────────────────────────────────────
    // 降级 — 本地环形缓冲区
    // ─────────────────────────────────────────────────────────

    private void writeToLocalBuffer(String msgId, TraceEvent event) {
        localBuffer.addLast(new LocalTraceEntry(msgId, event));
        while (localBuffer.size() > LOCAL_BUFFER_MAX) {
            localBuffer.pollFirst();
        }
        // 活跃索引仍更新，保证超时检测正常
    }

    private TraceResult readFromLocalBuffer(String msgId) {
        List<TraceEvent> events = localBuffer.stream()
                .filter(e -> e.msgId().equals(msgId))
                .map(LocalTraceEntry::event)
                .collect(Collectors.toList());

        if (events.isEmpty()) return null;

        maybeAppendTimeout(msgId, events);
        return buildResult(msgId, null, null, events);
    }

    // ─────────────────────────────────────────────────────────
    // 结果构建
    // ─────────────────────────────────────────────────────────

    private TraceResult buildResult(String msgId, Long fromUid, Long toUid, List<TraceEvent> events) {
        String currentState = events.isEmpty() ? null : events.get(events.size() - 1).getState();
        return new TraceResult(msgId, fromUid, toUid, currentState, Collections.unmodifiableList(events));
    }

    /**
     * 追踪查询结果。
     */
    public record TraceResult(
            String msgId,
            Long fromUid,
            Long toUid,
            String currentState,
            List<TraceEvent> states) {}
}
