package com.itgig.service;

import com.itgig.common.BusinessException;
import com.itgig.common.ErrorCode;
import com.itgig.common.PageResult;
import com.itgig.domain.entity.Notification;
import com.itgig.domain.enums.NotificationType;
import com.itgig.dto.NotificationDtos;
import com.itgig.repository.NotificationRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * SPEC §6.9 通知：站内落库 + SSE 实时推送双通道。
 * 所有业务服务只调用 notify(...)，不直接操作通知仓储。
 */
@Service
public class NotificationService {

    private final NotificationRepository repo;
    private final SseService sseService;

    public NotificationService(NotificationRepository repo, SseService sseService) {
        this.repo = repo;
        this.sseService = sseService;
    }

    /** 写通知并即时推送（payload 即 NotificationView，前端免二次拉取） */
    @Transactional
    public Notification notify(Long userId, NotificationType type, String title, String content, String link) {
        Notification n = new Notification();
        n.setUserId(userId);
        n.setType(type);
        n.setTitle(title);
        n.setContent(content);
        n.setLink(link);
        n.setReadFlag(false);
        n = repo.save(n);
        sseService.push(userId, "notification", toView(n));
        return n;
    }

    /** 分页查询：type 可空（§6.8 GET /api/notifications?type=&unreadOnly=&page=&size=） */
    @Transactional(readOnly = true)
    public PageResult<NotificationDtos.NotificationView> page(Long userId, NotificationType type,
                                                              Boolean unreadOnly, int page, int size) {
        Specification<Notification> spec = (root, cq, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(cb.equal(root.get("userId"), userId));
            if (type != null) {
                ps.add(cb.equal(root.get("type"), type));
            }
            if (Boolean.TRUE.equals(unreadOnly)) {
                ps.add(cb.isFalse(root.get("readFlag")));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        Page<Notification> result = repo.findAll(spec,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by(Sort.Direction.DESC, "id")));
        return PageResult.of(result, NotificationService::toView);
    }

    /** 删除单条通知：仅本人（越权 2002/403） */
    @Transactional
    public void delete(Long id, Long currentUserId) {
        Notification n = repo.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "通知不存在"));
        if (!n.getUserId().equals(currentUserId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        repo.delete(n);
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        return repo.countByUserIdAndReadFlagFalse(userId);
    }

    /** 单条已读：仅本人（越权 2002/403） */
    @Transactional
    public void markRead(Long id, Long currentUserId) {
        Notification n = repo.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (!n.getUserId().equals(currentUserId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        n.setReadFlag(true);
        repo.save(n);
    }

    @Transactional
    public int markAllRead(Long currentUserId) {
        return repo.markAllRead(currentUserId);
    }

    public static NotificationDtos.NotificationView toView(Notification n) {
        return new NotificationDtos.NotificationView(
                n.getId(), n.getType(), n.getType().getLabel(), n.getTitle(), n.getContent(),
                n.getLink(), n.getReadFlag(), n.getCreatedAt());
    }
}
