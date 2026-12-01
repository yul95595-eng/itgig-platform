package com.itgig.service;

import com.itgig.common.BusinessException;
import com.itgig.common.ErrorCode;
import com.itgig.domain.entity.ChatMessage;
import com.itgig.domain.entity.Conversation;
import com.itgig.domain.entity.Project;
import com.itgig.domain.entity.Requirement;
import com.itgig.domain.entity.User;
import com.itgig.domain.enums.ConversationType;
import com.itgig.domain.enums.NotificationType;
import com.itgig.dto.ChatDtos;
import com.itgig.repository.ChatMessageRepository;
import com.itgig.repository.ConversationRepository;
import com.itgig.repository.UserRepository;
import com.itgig.security.SecurityPrincipal;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * SPEC §6.8 会话与站内消息。
 * 关键业务规则（中文注释说明）：
 * 1) 会话按 (conversation_type, ref_id, userA, userB) 唯一，且约定 userA.id < userB.id，
 *    保证同一业务对象上双向只有一条会话；打开会话为"创建或返回"语义；
 * 2) 对方身份一律由服务端按业务对象推导（需求→发布者，项目→交易对手），
 *    绝不信任请求里的 peerId 作为身份来源（防越权，旧项目缺陷）；
 * 3) 发消息后更新会话 lastMessage 指针，并向对方推送 MESSAGE 通知（未读数以
 *    "非本人发送且未读"统计）；消息分页用 before 游标（取更早的消息）。
 */
@Service
public class ChatService {

    private final ConversationRepository conversationRepository;
    private final ChatMessageRepository messageRepository;
    private final UserRepository userRepository;
    private final RequirementService requirementService;
    private final ProjectService projectService;
    private final NotificationService notificationService;
    private final ViewMapper viewMapper;

    public ChatService(ConversationRepository conversationRepository,
                       ChatMessageRepository messageRepository,
                       UserRepository userRepository,
                       RequirementService requirementService,
                       ProjectService projectService,
                       NotificationService notificationService,
                       ViewMapper viewMapper) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.userRepository = userRepository;
        this.requirementService = requirementService;
        this.projectService = projectService;
        this.notificationService = notificationService;
        this.viewMapper = viewMapper;
    }

    /** 打开（或创建）会话：POST /api/conversations */
    @Transactional
    public ChatDtos.ConversationView open(ChatDtos.OpenConversationRequest req, SecurityPrincipal me) {
        Long peerId = derivePeer(req.conversationType(), req.refId(), me);
        if (peerId.equals(me.getUserId())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不能与自己建立会话");
        }
        // 规范化 a < b，保证双向唯一一条
        Long a = Math.min(me.getUserId(), peerId);
        Long b = Math.max(me.getUserId(), peerId);
        Conversation c = conversationRepository
                .findByConversationTypeAndRefIdAndUserAIdAndUserBId(req.conversationType(), req.refId(), a, b)
                .orElseGet(() -> {
                    Conversation nc = new Conversation();
                    nc.setConversationType(req.conversationType());
                    nc.setRefId(req.refId());
                    nc.setUserA(user(a));
                    nc.setUserB(user(b));
                    return conversationRepository.save(nc);
                });
        return view(c, me.getUserId());
    }

    /** 发送消息：POST /api/conversations/{id}/messages */
    @Transactional
    public ChatDtos.MessageView send(Long conversationId, ChatDtos.SendMessageRequest req, SecurityPrincipal me) {
        Conversation c = require(conversationId);
        requireParticipant(c, me.getUserId());
        Long peerId = peerOf(c, me.getUserId());

        ChatMessage m = new ChatMessage();
        m.setConversation(c);
        m.setSenderId(me.getUserId());
        m.setContent(req.content());
        m.setFileUrls(ViewMapper.join(req.fileUrls()));
        m.setIsRead(false);
        ChatMessage saved = messageRepository.save(m);

        c.setLastMessageId(saved.getId());
        c.setLastMessageAt(LocalDateTime.now());
        conversationRepository.save(c);

        User mine = user(me.getUserId());
        String preview = saved.getContent();
        if (preview.length() > 60) {
            preview = preview.substring(0, 60) + "…";
        }
        notificationService.notify(peerId, NotificationType.MESSAGE,
                mine.getNickname() + " 给你发来一条消息", preview, "/chat/" + c.getId());
        return toView(saved, me.getUserId());
    }

    /** 我的会话列表：GET /api/conversations（按最后消息时间倒序） */
    @Transactional(readOnly = true)
    public List<ChatDtos.ConversationView> list(SecurityPrincipal me) {
        List<Conversation> all = conversationRepository.findForUser(me.getUserId());
        List<ChatDtos.ConversationView> views = new ArrayList<>();
        for (Conversation c : all) {
            views.add(view(c, me.getUserId()));
        }
        views.sort(Comparator.comparing(ChatDtos.ConversationView::lastMessageAt,
                Comparator.nullsFirst(Comparator.reverseOrder())));
        return views;
    }

    /**
     * 会话消息分页：GET /api/conversations/{id}/messages?before=&size=20。
     * before=最早已加载消息 id（游标），返回其之前的更早消息；无 before 取最新一页。
     * 输出按时间升序（前端直接渲染）。
     */
    @Transactional(readOnly = true)
    public List<ChatDtos.MessageView> messages(Long conversationId, Long before, int size, SecurityPrincipal me) {
        Conversation c = require(conversationId);
        requireParticipant(c, me.getUserId());
        int sz = Math.min(Math.max(size, 1), 100);
        var pageable = PageRequest.of(0, sz);
        List<ChatMessage> page = (before != null
                ? messageRepository.findBefore(conversationId, before, pageable)
                : messageRepository.findByConversationIdOrderByIdDesc(conversationId, pageable)).getContent();
        List<ChatMessage> asc = new ArrayList<>(page);
        java.util.Collections.reverse(asc);
        List<ChatDtos.MessageView> out = new ArrayList<>();
        for (ChatMessage m : asc) {
            out.add(toView(m, me.getUserId()));
        }
        return out;
    }

    /** 将会话中"对方发来的"消息标记已读：PUT /api/conversations/{id}/read */
    @Transactional
    public int markRead(Long conversationId, SecurityPrincipal me) {
        Conversation c = require(conversationId);
        requireParticipant(c, me.getUserId());
        return messageRepository.markConversationRead(conversationId, me.getUserId());
    }

    // ------------------------------------------------------------------
    // 内部工具
    // ------------------------------------------------------------------

    /** 服务端推导对方：需求 → 发布者；项目 → 交易对手 */
    private Long derivePeer(ConversationType type, Long refId, SecurityPrincipal me) {
        if (type == ConversationType.REQUIREMENT) {
            Requirement r = requirementService.require(refId);
            if (r.getClientId().equals(me.getUserId())) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "你是该需求的发布者，无需向自己咨询");
            }
            return r.getClientId();
        }
        if (type == ConversationType.PROJECT) {
            Project p = projectService.require(refId);
            if (p.getClientId().equals(me.getUserId())) {
                return p.getDeveloperId();
            }
            if (p.getDeveloperId().equals(me.getUserId())) {
                return p.getClientId();
            }
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有项目双方可以沟通");
        }
        throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的会话类型");
    }

    private Conversation require(Long id) {
        return conversationRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "会话不存在"));
    }

    private void requireParticipant(Conversation c, Long userId) {
        if (!c.getUserAId().equals(userId) && !c.getUserBId().equals(userId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "非会话参与者");
        }
    }

    private Long peerOf(Conversation c, Long userId) {
        return c.getUserAId().equals(userId) ? c.getUserBId() : c.getUserAId();
    }

    private User user(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "用户不存在: " + id));
    }

    private ChatDtos.ConversationView view(Conversation c, Long meId) {
        Long peerId = peerOf(c, meId);
        String refTitle = null;
        try {
            if (c.getConversationType() == ConversationType.REQUIREMENT) {
                refTitle = requirementService.require(c.getRefId()).getTitle();
            } else {
                refTitle = projectService.require(c.getRefId()).getTitle();
            }
        } catch (BusinessException ignore) {
            // 业务对象已不可见时标题留空，不影响会话本身
        }
        String lastMessage = c.getLastMessageId() == null ? null
                : messageRepository.findById(c.getLastMessageId())
                        .map(ChatMessage::getContent).orElse(null);
        long unread = messageRepository
                .countByConversationIdAndIsReadFalseAndSenderIdNot(c.getId(), meId);
        return new ChatDtos.ConversationView(c.getId(), c.getConversationType(),
                c.getConversationType().getLabel(), c.getRefId(), refTitle,
                viewMapper.brief(peerId), lastMessage, c.getLastMessageAt(), unread);
    }

    private ChatDtos.MessageView toView(ChatMessage m, Long meId) {
        User sender = user(m.getSenderId());
        return new ChatDtos.MessageView(m.getId(), m.getSenderId(), sender.getNickname(),
                sender.getAvatarUrl(), m.getContent(), ViewMapper.csv(m.getFileUrls()),
                Boolean.TRUE.equals(m.getIsRead()), m.getCreatedAt(),
                m.getSenderId().equals(meId));
    }
}
