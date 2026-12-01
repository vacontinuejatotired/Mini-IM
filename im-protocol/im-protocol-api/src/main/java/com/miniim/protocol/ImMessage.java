package com.miniim.protocol;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImMessage {

    /** 客户端生成的唯一消息 ID */
    private String msgId;

    /** 发送者 UID */
    private Long fromUid;

    /** 接收者 UID */
    private Long toUid;

    /** 会话内递增序号（服务端分配） */
    private Long seqId;

    /** 会话标识 */
    private String sessionKey;

    /** 消息内容 */
    private String content;

    /** 消息类型 */
    private MessageType type;

    /** 时间戳（毫秒） */
    private Long timestamp;

    /** 对方是否已读（仅 PULL/READ 通知时有效） */
    private Boolean read;

    /**
     * 计算会话 key：min(uid1, uid2)_max(uid1, uid2)
     */
    public static String buildSessionKey(Long uid1, Long uid2) {
        long min = Math.min(uid1, uid2);
        long max = Math.max(uid1, uid2);
        return min + "_" + max;
    }
}
