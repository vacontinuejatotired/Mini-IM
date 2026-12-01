package com.miniim.controller;

import com.miniim.common.annotation.UserId;
import com.miniim.common.Result;
import com.miniim.message.service.MessageService;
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
    public Result<?> clearUnread(@RequestParam Long fromUid, @UserId Long userId) {
        messageService.clearUnread(userId, fromUid);
        log.debug("Cleared unread for userId={} from fromUid={}", userId, fromUid);
        return Result.ok();
    }
}
