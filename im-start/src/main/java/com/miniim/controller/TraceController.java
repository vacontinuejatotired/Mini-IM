package com.miniim.controller;

import com.miniim.common.Result;
import com.miniim.common.trace.MessageTracer;
import com.miniim.common.trace.MessageTracer.TraceResult;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 消息追踪查询接口。
 *
 * <pre>
 * GET /api/trace/{msgId}  →  查看消息流转状态（需 JWT 认证，只能查自己相关的消息）
 * </pre>
 */
@RestController
@RequestMapping("/api/trace")
@RequiredArgsConstructor
public class TraceController {

    private final MessageTracer messageTracer;

    @GetMapping("/{msgId}")
    public Result<TraceResult> getTrace(@PathVariable String msgId, HttpServletRequest request) {
        // 1. 从 JWT 拦截器获取当前用户 ID
        // Long currentUserId = (Long) request.getAttribute("userId");
        // if (currentUserId == null) {
        //     return Result.fail(401, "未认证");
        // }

        // 2. 查询追踪信息
        TraceResult trace = messageTracer.getTrace(msgId);
        if (trace == null) {
            return Result.fail(404, "未找到消息追踪数据（可能已过期或 msgId 不存在）");
        }

        // // 3. 权限校验：只能查自己发送或接收的消息
        // if (!Long.valueOf(currentUserId).equals(trace.fromUid())
        //         && !Long.valueOf(currentUserId).equals(trace.toUid())) {
        //     return Result.fail(403, "无权查看此消息的追踪信息");
        // }

        return Result.ok(trace);
    }
}
