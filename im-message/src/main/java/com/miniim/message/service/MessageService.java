package com.miniim.message.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.miniim.common.Constants;
import com.miniim.message.entity.Message;
import com.miniim.message.mapper.MessageMapper;
import com.miniim.protocol.ImMessage;
import com.miniim.protocol.MessageType;
import com.miniim.transport.Session;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class MessageService {

    private final MessageMapper messageMapper;
    private final RedisTemplate<String, Object> redisTemplate;

    private static final String SEQ_KEY_PREFIX = "im:seq:";
    /**
     * 持久化消息并分配会话级 seqId。
     *
     * @return 分配了 seqId 的 ImMessage
     */
    public ImMessage persist(ImMessage msg) {
        // 原子分配 seqId
        String seqKey = SEQ_KEY_PREFIX + msg.getSessionKey();
        Long seqId = redisTemplate.opsForValue().increment(seqKey);

        Message entity = Message.builder()
                .msgId(msg.getMsgId())
                .sessionKey(msg.getSessionKey())
                .fromUid(msg.getFromUid())
                .toUid(msg.getToUid())
                .seqId(seqId)
                .content(msg.getContent())
                .contentType(0)
                .status(0)
                .isRead(0)
                .createdAt(LocalDateTime.now())
                .build();

        try {
            //直接插入未免太吃数据库性能了
            //不考虑先落库redis，然后批量插mysql吗？
            //TODO这里绝对需要优化，不能直接更新数据库
            messageMapper.insert(entity);
            //异常这里不止唯一索引冲突，还有其他异常，比如数据库连接异常等
        } catch ( Exception e) {
            // 唯一索引冲突 → 消息重复，查询已有记录返回
            Message existing = findDuplicate(msg.getSessionKey(), msg.getFromUid(), msg.getMsgId());
            if (existing != null) {
                msg.setSeqId(existing.getSeqId());
                return msg;
            }
            throw e;
        }

        // 更新未读数
        String unreadKey = Constants.REDIS_PREFIX_UNREAD + msg.getToUid() + ":" + msg.getFromUid();
        redisTemplate.opsForValue().increment(unreadKey);
        redisTemplate.expire(unreadKey, java.time.Duration.ofDays(30));

        msg.setSeqId(seqId);
        log.info("Message persisted: msgId={}, seqId={}, sessionKey={}, from={}, to={}",
                msg.getMsgId(), seqId, msg.getSessionKey(), msg.getFromUid(), msg.getToUid());
        return msg;
    }

    /**
     * 拉取会话历史消息。
     */
    public List<Message> pullHistory(String sessionKey, Long lastSeqId, int limit) {
        return messageMapper.findBySessionAndSeq(sessionKey, lastSeqId, limit);
    }

    /**
     * 拉取用户离线消息。
     */
    public List<Message> pullOffline(Long userId) {
        return messageMapper.findUnreadMessages(userId, 100);
    }

    /**
     * 标记消息已读。
     */
    public void markRead(Long messageId) {
        Message msg = new Message();
        msg.setId(messageId);
        msg.setIsRead(1);
        //TODO这里绝对需要优化，不能直接更新数据库
        messageMapper.updateById(msg);
    }

    /**
     * 清除未读数。
     */
    public void clearUnread(Long userId, Long fromUid) {
        String unreadKey = Constants.REDIS_PREFIX_UNREAD + userId + ":" + fromUid;
        redisTemplate.delete(unreadKey);
    }

    /**
     * 获取未读数。
     */
    public Long getUnreadCount(Long userId, Long fromUid) {
        String unreadKey = Constants.REDIS_PREFIX_UNREAD + userId + ":" + fromUid;
        Object val = redisTemplate.opsForValue().get(unreadKey);
        return val != null ? Long.parseLong(val.toString()) : 0L;
    }

    /**
     * 批量标记已读，使用 OFFLINE_MSG_BATCH_SIZE 作为单次上限。
     * @return 更新的行数
     */
    public int markReadUpTo(Long userId, Long maxSeqId) {
        int updated = messageMapper.markReadBatch(userId, maxSeqId, Constants.OFFLINE_MSG_BATCH_SIZE);
        if (updated > 0) {
            log.info("Marked {} messages as read for userId={} up to seqId={}",
                    updated, userId, maxSeqId);
        }
        return updated;
    }

    /**
     * 拉取离线/历史消息。
     * 时机设置在认证之后再推消息
     * @return 离线消息列表,由transportServer处理
     */
    public List<ImMessage> handlePull(Session session, ImMessage message) {
        // if (!session.isAuthenticated()) {
        //     imGatewayServer.sendError(session, "not_authenticated", "Please authenticate first");
        //     return new ArrayList<>();
        // }
        Long userId = session.getUserId();
        var messages = pullOffline(userId);
        List<ImMessage> imMessages = new ArrayList<>();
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
            // byte[] payload = messageCodec.encode(session, imMsg);
            // transportServer.sendTo(session.getSessionId(), payload);
            imMessages.add(imMsg);
        }
        log.debug("get {} offline messages to userId={}", imMessages.size(), userId);
        return imMessages;
    }
    /**
     * 查找重复消息。
     */
    private Message findDuplicate(String sessionKey, Long fromUid, String msgId) {
        LambdaQueryWrapper<Message> wrapper = new LambdaQueryWrapper<>();
        //可以考虑建索引,session_key,from_uid,msg_id
        //select * from message where session_key=? and from_uid=? and msg_id=? limit 1;
        wrapper.eq(Message::getSessionKey, sessionKey)
                .eq(Message::getFromUid, fromUid)
                .eq(Message::getMsgId, msgId);
        return messageMapper.selectOne(wrapper);
    }
}
