package com.itgig.service;

import com.itgig.common.BusinessException;
import com.itgig.common.ErrorCode;
import com.itgig.common.PageResult;
import com.itgig.domain.entity.Project;
import com.itgig.domain.entity.Review;
import com.itgig.domain.entity.User;
import com.itgig.domain.enums.NotificationType;
import com.itgig.domain.enums.ProjectStatus;
import com.itgig.domain.enums.ReviewDirection;
import com.itgig.dto.ProjectDtos;
import com.itgig.repository.ReviewRepository;
import com.itgig.repository.UserRepository;
import com.itgig.security.SecurityPrincipal;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * SPEC §6.6 双向互评。
 * 关键业务规则（中文注释说明）：
 * 1) 仅项目双方（客户/开发者）可评，第三方或管理员一律 403（严禁把 userId 当身份来源，
 *    当前用户只来自 SecurityPrincipal）；
 * 2) 项目必须 COMPLETED 才可互评，否则 5001；
 * 3) 每个项目每个方向只允许一条评价（uq_reviews_project_direction），重复提交 → 5005；
 * 4) 写入后立即重算被评人的平均分（保留 2 位，HALF_UP）与评价条数，
 *    并触发成长值（§5.3：收到评价 +50，4/5 星额外 +20）与站内通知。
 */
@Service
public class ReviewService {

    private final ProjectService projectService;
    private final ReviewRepository reviewRepository;
    private final UserRepository userRepository;
    private final GrowthService growthService;
    private final NotificationService notificationService;
    private final ViewMapper viewMapper;

    public ReviewService(ProjectService projectService,
                         ReviewRepository reviewRepository,
                         UserRepository userRepository,
                         GrowthService growthService,
                         NotificationService notificationService,
                         ViewMapper viewMapper) {
        this.projectService = projectService;
        this.reviewRepository = reviewRepository;
        this.userRepository = userRepository;
        this.growthService = growthService;
        this.notificationService = notificationService;
        this.viewMapper = viewMapper;
    }

    /** 发布评价（POST /api/projects/{id}/reviews） */
    @Transactional
    public ProjectDtos.ReviewView review(Long projectId, ProjectDtos.ReviewRequest req, SecurityPrincipal me) {
        Project p = projectService.require(projectId);
        // 身份匹配必须精确到交易双方：管理员也不能代替评价（评价是交易行为）
        ReviewDirection direction;
        Long toUserId;
        if (p.getClientId().equals(me.getUserId())) {
            direction = ReviewDirection.CLIENT_TO_DEVELOPER;
            toUserId = p.getDeveloperId();
        } else if (p.getDeveloperId().equals(me.getUserId())) {
            direction = ReviewDirection.DEVELOPER_TO_CLIENT;
            toUserId = p.getClientId();
        } else {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有项目双方可以互相评价");
        }
        if (p.getStatus() != ProjectStatus.COMPLETED) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "项目完成后才能评价");
        }
        // 一次性约束（§6.6 重复评价 5005）
        if (reviewRepository.existsByProjectIdAndDirection(p.getId(), direction)) {
            throw new BusinessException(ErrorCode.ALREADY_REVIEWED);
        }

        Review r = new Review();
        r.setProject(p);
        r.setFromUserId(me.getUserId());
        r.setToUserId(toUserId);
        r.setDirection(direction);
        r.setScore(req.score());
        r.setQualityScore(req.qualityScore());
        r.setSpeedScore(req.speedScore());
        r.setServiceScore(req.serviceScore());
        r.setTags(ViewMapper.join(req.tags()));
        r.setComment(req.comment());
        Review saved = reviewRepository.save(r);

        // 重算被评人聚合分：CLIENT_TO_DEVELOPER 计入开发者的 devRating*，
        // DEVELOPER_TO_CLIENT 计入客户身份的 clientRating*（User 字段语义见实体注释）
        recalcAggregateRating(toUserId, direction);

        // 成长值：收到评价 +50，4 星及以上 +20（§5.3）
        growthService.onReviewReceived(toUserId, req.score());

        String fromName = viewMapper.brief(me.getUserId()).nickname();
        notificationService.notify(toUserId, NotificationType.REVIEW,
                "收到一条新评价",
                fromName + " 评价了项目《" + p.getTitle() + "》，评分 " + req.score() + " 星。",
                "/projects/" + p.getId());
        return viewMapper.review(saved);
    }

    /** 被评人收到的评价分页（GET /api/users/{id}/reviews?direction&page&size） */
    @Transactional(readOnly = true)
    public PageResult<ProjectDtos.ReviewView> receivedByUser(Long userId, ReviewDirection direction,
                                                             int page, int size) {
        viewMapper.user(userId); // 用户不存在 → 3001/404
        Specification<Review> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(cb.equal(root.get("toUserId"), userId));
            if (direction != null) {
                ps.add(cb.equal(root.get("direction"), direction));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        int sz = Math.min(Math.max(size, 1), 100);
        Page<Review> result = reviewRepository.findAll(spec,
                PageRequest.of(Math.max(page, 0), sz, Sort.by(Sort.Direction.DESC, "id")));
        return PageResult.of(result, viewMapper::review);
    }

    /** 项目上已产生的两条方向评价（供项目详情组装，可空） */
    @Transactional(readOnly = true)
    public java.util.Optional<Review> find(Long projectId, ReviewDirection direction) {
        return reviewRepository.findByProjectIdAndDirection(projectId, direction);
    }

    /**
     * 重算被评人聚合评分（§6.6）。
     * 均分与计数都必须限定 direction：User 上有 dev_rating_* 与 client_rating_* 两组字段，
     * 双身份用户（既是客户又是开发者）收到的两个方向的评价若不分口径聚合，
     * 会互相污染对方的均分与条数。
     */
    private void recalcAggregateRating(Long toUserId, ReviewDirection direction) {
        Double avg = reviewRepository.avgScoreByToUserAndDirection(toUserId, direction);
        long cnt = reviewRepository.countByToUserIdAndDirection(toUserId, direction);
        BigDecimal avg2 = BigDecimal.valueOf(avg == null ? 0d : avg).setScale(2, RoundingMode.HALF_UP);
        User to = userRepository.findById(toUserId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "被评用户不存在"));
        if (direction == ReviewDirection.CLIENT_TO_DEVELOPER) {
            to.setDevRatingAvg(avg2);
            to.setDevRatingCount((int) cnt);
        } else {
            to.setClientRatingAvg(avg2);
            to.setClientRatingCount((int) cnt);
        }
        userRepository.save(to);
    }
}
