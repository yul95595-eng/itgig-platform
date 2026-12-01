package com.itgig.dto;

import com.itgig.domain.enums.ConversationType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

/** SPEC §6.8 会话与消息 DTO。 */
public final class ChatDtos {

    private ChatDtos() {}

    /**
     * 打开（或创建）某业务对象上的双向会话：需求咨询 REQUIREMENT / 项目沟通 PROJECT。
     * SPEC §6.8 请求体仅 {conversationType, refId}：对方身份由服务端按业务对象推导
     * （需求→发布者，项目→交易对手），peerId 仅作前端提示性冗余，可空且不作为身份来源。
     */
    public record OpenConversationRequest(
            @NotNull ConversationType conversationType,
            @NotNull Long refId,
            Long peerId) {}

    /** 发送消息请求（JSON body） */
    public record SendMessageRequest(
            @NotBlank @Size(max = 2000) String content,
            List<String> fileUrls) {}

    /** 会话列表项：peer 为对方简要卡片 */
    public record ConversationView(
            Long id,
            ConversationType conversationType,
            String conversationTypeLabel,
            Long refId,
            String refTitle,
            UserDtos.UserBrief peer,
            String lastMessage,
            LocalDateTime lastMessageAt,
            Long unreadCount) {}

    /** 消息视图：mine = 发送者是否为当前登录者 */
    public record MessageView(
            Long id,
            Long senderId,
            String senderName,
            String senderAvatar,
            String content,
            List<String> fileUrls,
            Boolean isRead,
            LocalDateTime createdAt,
            boolean mine) {}
}
