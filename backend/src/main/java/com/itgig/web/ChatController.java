package com.itgig.web;

import com.itgig.common.ApiResponse;
import com.itgig.dto.ChatDtos.ConversationView;
import com.itgig.dto.ChatDtos.MessageView;
import com.itgig.dto.ChatDtos.OpenConversationRequest;
import com.itgig.dto.ChatDtos.SendMessageRequest;
import com.itgig.security.CurrentUser;
import com.itgig.security.SecurityPrincipal;
import com.itgig.service.ChatService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * SPEC §6.8 会话端点。参与者校验在 ChatService（requireParticipant），
 * 消息发送会同步推送 SSE 与站内通知。
 */
@RestController
@RequestMapping("/api/conversations")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    /** 会话列表（按最后消息时间倒序，含未读数） */
    @GetMapping
    public ApiResponse<List<ConversationView>> list() {
        return ApiResponse.ok(chatService.list(CurrentUser.require()));
    }

    /** 创建或返回既有会话（同一 ref+双方幂等） */
    @PostMapping
    public ApiResponse<ConversationView> open(@Valid @RequestBody OpenConversationRequest req) {
        return ApiResponse.ok(chatService.open(req, CurrentUser.require()));
    }

    /** 历史消息：before=消息 id 游标向前翻页，默认 20 条 */
    @GetMapping("/{id}/messages")
    public ApiResponse<List<MessageView>> messages(@PathVariable Long id,
                                                   @RequestParam(required = false) Long before,
                                                   @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(chatService.messages(id, before, size, CurrentUser.require()));
    }

    /** 发送消息 */
    @PostMapping("/{id}/messages")
    public ApiResponse<MessageView> send(@PathVariable Long id,
                                         @Valid @RequestBody SendMessageRequest req) {
        return ApiResponse.ok(chatService.send(id, req, CurrentUser.require()));
    }

    /** 标记已读：返回本次清零的未读条数 */
    @PutMapping("/{id}/read")
    public ApiResponse<Integer> markRead(@PathVariable Long id) {
        SecurityPrincipal me = CurrentUser.require();
        return ApiResponse.ok(chatService.markRead(id, me));
    }
}
