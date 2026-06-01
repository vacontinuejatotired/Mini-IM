package com.miniim.message.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.miniim.message.entity.Message;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface MessageMapper extends BaseMapper<Message> {

    @Select("SELECT * FROM message WHERE session_key = #{sessionKey} " +
            "AND seq_id > #{lastSeqId} ORDER BY seq_id ASC LIMIT #{limit}")
    List<Message> findBySessionAndSeq(
            @Param("sessionKey") String sessionKey,
            @Param("lastSeqId") Long lastSeqId,
            @Param("limit") int limit);

    @Select("SELECT * FROM message WHERE to_uid = #{toUid} AND is_read = 0 " +
            "ORDER BY seq_id ASC LIMIT #{limit}")
    List<Message> findUnreadMessages(
            @Param("toUid") Long toUid,
            @Param("limit") int limit);

    @Select("SELECT COALESCE(MAX(seq_id), 0) FROM message WHERE session_key = #{sessionKey}")
    Long getMaxSeqId(@Param("sessionKey") String sessionKey);

    /**
     * 批量标记已读，最多限 limit 条（防止单次 UPDATE 影响太多行）。
     */
    @Update("UPDATE message SET is_read = 1 WHERE to_uid = #{toUid} AND is_read = 0 AND seq_id <= #{maxSeqId} LIMIT #{limit}")
    int markReadBatch(@Param("toUid") Long toUid, @Param("maxSeqId") Long maxSeqId, @Param("limit") int limit);
}
