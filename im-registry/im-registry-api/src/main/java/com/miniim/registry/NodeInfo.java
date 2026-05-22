package com.miniim.registry;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NodeInfo {

    /** 节点唯一 ID */
    private String nodeId;

    /** IP 地址 */
    private String host;

    /** 端口 */
    private int port;

    /** 传输类型 */
    private String transportType;

    /** 当前连接的 userId */
    private Set<Long> userIds;

    /** 最后心跳时间戳（毫秒） */
    private long lastHeartbeat;

    public boolean isAlive(long timeoutMs) {
        return System.currentTimeMillis() - lastHeartbeat < timeoutMs;
    }
}
