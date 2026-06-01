package com.miniim.common.trace;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 消息追踪事件 — 记录消息在处理流程中的一个阶段。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TraceEvent {

    /** 阶段名称，如 DECODED、PERSISTED、ACK_SENT、ROUTED、DELIVERED_TO_USER */
    private String state;

    /** 事件发生时间戳（毫秒） */
    private long timestamp;

    /** 处理该阶段的组件名，如 ImGatewayServer、WebSocketTransportServer */
    private String component;

    /** 附加描述，如 "type=CHAT"、"toUid=2" */
    private String detail;
}
