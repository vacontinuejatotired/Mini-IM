package com.miniim.controller;

import com.miniim.common.Result;
import com.miniim.message.service.MessageService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 未读数管理接口。
 *
 * <pre>
 * POST /api/message/clearUnread?fromUid=2  →  清除与某人的未读数（进入会话时调用）
 * </pre>
 */
@Slf4j
@RestController
@RequestMapping("/api/message")
@RequiredArgsConstructor
public class UnreadController {

    private final MessageService messageService;

    @PostMapping("/clearUnread")
    public Result<?> clearUnread(@RequestParam Long fromUid, HttpServletRequest request) {
        // TODO: userId 获取方式待你指导修改
        Long currentUserId = (Long) request.getAttribute("userId");
        if (currentUserId == null) {
            return Result.fail(401, "未认证");
        }
        messageService.clearUnread(currentUserId, fromUid);
        log.debug("Cleared unread for userId={} from fromUid={}", currentUserId, fromUid);
        return Result.ok();
    }
}
