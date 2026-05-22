package com.miniim.message.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("message")
public class Message {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 客户端生成的唯一消息 ID */
    private String msgId;

    /** 会话标识 */
    private String sessionKey;

    /** 发送者 UID */
    private Long fromUid;

    /** 接收者 UID */
    private Long toUid;

    /** 会话内递增序号 */
    private Long seqId;

    /** 消息内容 */
    private String content;

    /** 内容类型：0=JSON, 1=Protobuf */
    private Integer contentType;

    /** 状态：0=正常, 1=已撤回 */
    private Integer status;

    /** 是否已读 */
    private Integer isRead;

    /** 创建时间 */
    private LocalDateTime createdAt;
}
