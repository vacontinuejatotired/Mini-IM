package com.miniim.controller;

import com.miniim.common.Result;
import com.miniim.common.trace.MessageTracer;
import com.miniim.common.trace.MessageTracer.TraceResult;
import com.miniim.message.entity.Message;
import com.miniim.message.service.MessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 消息追踪查询接口。
 * 就是拿来测试用的接口，不做权限校验，本项目还没有正式上线。
 * <pre>
 * GET /api/trace/{msgId}              →  查看消息流转状态（调试用，暂时不鉴权）
 * GET /api/trace/recent?limit=20      →  查看最近 N 条消息列表
 * </pre>
 */
@RestController
@RequestMapping("/api/trace")
@RequiredArgsConstructor
public class TraceController {

    private final MessageTracer messageTracer;
    private final MessageService messageService;

    private static final DateTimeFormatter DTF = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss");
    private static final int CONTENT_PREVIEW_MAX = 50;

    /**
     * 查看消息流转状态。
     */
    @GetMapping("/{msgId}")
    public Result<TraceResult> getTrace(@PathVariable String msgId) {
        TraceResult trace = messageTracer.getTrace(msgId);
        if (trace == null) {
            return Result.fail(404, "未找到消息追踪数据（可能已过期或 msgId 不存在）");
        }

        return Result.ok(trace);
    }

    /**
     * 查看最近 N 条消息列表（Trace 调试面板用）。
     */
    @GetMapping("/recent")
    public Result<List<RecentMessageVO>> getRecentMessages(
            @RequestParam(defaultValue = "20") int limit) {
        // 限制最大 100 条，防止拉取过多
        int capped = Math.min(limit, 100);
        List<Message> messages = messageService.getRecentMessages(capped);
        List<RecentMessageVO> vos = messages.stream()
                .map(this::toRecentVO)
                .toList();
        return Result.ok(vos);
    }

    private RecentMessageVO toRecentVO(Message msg) {
        String preview = msg.getContent();
        if (preview != null && preview.length() > CONTENT_PREVIEW_MAX) {
            preview = preview.substring(0, CONTENT_PREVIEW_MAX) + "...";
        }
        return new RecentMessageVO(
                msg.getMsgId(),
                msg.getFromUid(),
                msg.getToUid(),
                msg.getSessionKey(),
                msg.getSeqId(),
                preview,
                msg.getCreatedAt() != null ? msg.getCreatedAt().format(DTF) : null
        );
    }

    /**
     * 最近消息的轻量 VO。
     */
    public record RecentMessageVO(
            String msgId,
            Long fromUid,
            Long toUid,
            String sessionKey,
            Long seqId,
            String contentPreview,
            String createdAt) {}
}
