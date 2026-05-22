package com.miniim.registry.redis;

import com.miniim.registry.NodeInfo;
import com.miniim.registry.ServiceRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 基于 Redis 的服务注册实现。
 *
 * Key 设计：
 * - node:{nodeId} → Hash   (节点信息)
 * - online:{userId} → String (所在 nodeId)
 * - nodes → Set (所有节点 ID 集合)
 */
@Slf4j
public class RedisServiceRegistry implements ServiceRegistry {

    private static final String KEY_PREFIX_NODE = "im:node:";
    private static final String KEY_PREFIX_ONLINE = "im:online:";
    private static final String KEY_NODES = "im:nodes";
    private static final Duration NODE_TTL = Duration.ofSeconds(120);

    private final RedisTemplate<String, Object> redisTemplate;

    public RedisServiceRegistry(RedisTemplate<String, Object> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public void register(NodeInfo node) {
        String key = KEY_PREFIX_NODE + node.getNodeId();
        redisTemplate.opsForHash().put(key, "nodeId", node.getNodeId());
        redisTemplate.opsForHash().put(key, "host", node.getHost());
        redisTemplate.opsForHash().put(key, "port", String.valueOf(node.getPort()));
        redisTemplate.opsForHash().put(key, "transportType", node.getTransportType());
        redisTemplate.opsForHash().put(key, "lastHeartbeat", String.valueOf(System.currentTimeMillis()));
        redisTemplate.expire(key, NODE_TTL);

        redisTemplate.opsForSet().add(KEY_NODES, node.getNodeId());
        log.info("Node registered: {}", node.getNodeId());
    }

    @Override
    public void deregister(String nodeId) {
        redisTemplate.delete(KEY_PREFIX_NODE + nodeId);
        redisTemplate.opsForSet().remove(KEY_NODES, nodeId);
        log.info("Node deregistered: {}", nodeId);
    }

    @Override
    public Optional<NodeInfo> lookup(Long userId) {
        String nodeId = (String) redisTemplate.opsForValue().get(KEY_PREFIX_ONLINE + userId);
        if (nodeId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(buildFromHash(nodeId));
    }

    @Override
    public List<NodeInfo> getAllNodes() {
        Set<Object> nodeIds = redisTemplate.opsForSet().members(KEY_NODES);
        if (nodeIds == null || nodeIds.isEmpty()) {
            return Collections.emptyList();
        }
        return nodeIds.stream()
                .map(id -> buildFromHash((String) id))
                .filter(n -> n != null)
                .collect(Collectors.toList());
    }

    @Override
    public void heartbeat(String nodeId) {
        String key = KEY_PREFIX_NODE + nodeId;
        redisTemplate.opsForHash().put(key, "lastHeartbeat", String.valueOf(System.currentTimeMillis()));
        redisTemplate.expire(key, NODE_TTL);
    }

    @Override
    public void updateUserBinding(String nodeId, Long userId, boolean online) {
        String key = KEY_PREFIX_ONLINE + userId;
        if (online) {
            redisTemplate.opsForValue().set(key, nodeId, Duration.ofHours(24));
        } else {
            redisTemplate.delete(key);
        }
    }

    private NodeInfo buildFromHash(String nodeId) {
        String key = KEY_PREFIX_NODE + nodeId;
        var entries = redisTemplate.opsForHash().entries(key);
        if (entries.isEmpty()) return null;

        return NodeInfo.builder()
                .nodeId((String) entries.get("nodeId"))
                .host((String) entries.get("host"))
                .port(Integer.parseInt((String) entries.getOrDefault("port", "0")))
                .transportType((String) entries.get("transportType"))
                .lastHeartbeat(Long.parseLong((String) entries.getOrDefault("lastHeartbeat", "0")))
                .build();
    }
}
