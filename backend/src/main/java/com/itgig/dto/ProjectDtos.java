package com.itgig.dto;

import com.itgig.domain.enums.DeliverableStatus;
import com.itgig.domain.enums.ProjectStatus;
import com.itgig.domain.enums.ReviewDirection;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * SPEC §6.5 / §6.6 项目（成交订单）、交付物、评价 DTO。
 * actions.* 由 ProjectService 按 §5.1 状态机 + 当前身份计算，前端只读。
 */
public final class ProjectDtos {

    private ProjectDtos() {}

    /** 更新进度（POST /api/projects/{id}/progress）：progress 0-100，note 里程碑说明 */
    public record ProgressRequest(
            @NotNull @Min(0) @Max(100) Integer progress,
            @Size(max = 500) String note) {}

    /** 提交交付物（POST /api/projects/{id}/deliverables） */
    public record DeliverableRequest(
            @NotBlank @Size(max = 2000) String note,
            @NotNull @Size(min = 1) List<String> fileUrls) {}

    /** 要求修改（POST /api/projects/{id}/revision） */
    public record RevisionRequest(@NotBlank @Size(max = 500) String note) {}

    /** 验收通过（body 可选，SPEC 允许空 body，用可选 note 记录） */
    public record AcceptRequest(@Size(max = 500) String note) {}

    /** 取消项目（POST /api/projects/{id}/cancel） */
    public record CancelProjectRequest(@Size(max = 255) String reason) {}

    /** 发起纠纷（POST /api/projects/{id}/disputes） */
    public record CreateDisputeRequest(
            @NotBlank @Size(max = 100) String reason,
            @NotBlank @Size(max = 2000) String detail,
            BigDecimal claimAmount) {}

    /** 交付物视图（§6.5 DeliverableView） */
    public record DeliverableView(
            Long id,
            Integer round,
            String note,
            List<String> fileUrls,
            DeliverableStatus status,
            String statusLabel,
            Long submittedBy,
            LocalDateTime submittedAt,
            String reviewNote,
            LocalDateTime reviewedAt) {}

    /** 时间线节点 */
    public record TimelineItem(LocalDateTime time, String title, String description) {}

    /** 可执行动作集合（§6.5 actions.*，全部布尔） */
    public record ProjectActions(
            boolean canFund,
            boolean canUpdateProgress,
            boolean canDeliver,
            boolean canAccept,
            boolean canRequestRevision,
            boolean canCancel,
            boolean canDispute,
            boolean canReviewClient,
            boolean canReviewDeveloper) {}

    /** 项目视图（§6.5 ProjectView），client/developer 为 UserBrief */
    public record ProjectView(
            Long id,
            String projectNo,
            Long requirementId,
            Long proposalId,
            String title,
            UserDtos.UserBrief client,
            UserDtos.UserBrief developer,
            BigDecimal agreedPrice,
            BigDecimal feeRate,
            BigDecimal platformFee,
            BigDecimal escrowAmount,
            BigDecimal developerIncome,
            ProjectStatus status,
            String statusLabel,
            Integer progress,
            Integer deliverableRound,
            String milestoneNote,
            LocalDateTime fundedAt,
            LocalDateTime startedAt,
            LocalDateTime deliveredAt,
            LocalDateTime completedAt,
            LocalDateTime cancelledAt,
            String closeReason,
            LocalDateTime createdAt,
            ProjectActions actions,
            List<DeliverableView> deliverables,
            List<TimelineItem> timeline,
            ReviewView reviewClient,
            ReviewView reviewDeveloper) {}

    /** 发布评价请求（§6.6 POST /api/projects/{id}/reviews，JSON body） */
    public record ReviewRequest(
            @NotNull @Min(1) @Max(5) Integer score,
            @Min(1) @Max(5) Integer qualityScore,
            @Min(1) @Max(5) Integer speedScore,
            @Min(1) @Max(5) Integer serviceScore,
            List<String> tags,
            @Size(max = 1000) String comment) {}

    /** 评价视图（§6.6 ReviewView） */
    public record ReviewView(
            Long id,
            Long projectId,
            String projectTitle,
            ReviewDirection direction,
            String directionLabel,
            Integer score,
            Integer qualityScore,
            Integer speedScore,
            Integer serviceScore,
            List<String> tags,
            String comment,
            UserDtos.UserBrief fromUser,
            UserDtos.UserBrief toUser,
            LocalDateTime createdAt) {}

    /** 客户/开发者工作台统计（§6.5 dashboard 12 字段） */
    public record DashboardView(
            Long requirementCount,
            Long openCount,
            Long bidCount,
            Long activeProjects,
            Long completedProjects,
            BigDecimal totalEarned,
            BigDecimal totalSpent,
            BigDecimal balance,
            BigDecimal frozenAmount,
            BigDecimal avgRating,
            Long unreadMessages,
            Long unreadNotifications) {}

    /** 纠纷视图（管理端与项目详情共用） */
    public record DisputeView(
            Long id,
            Long projectId,
            String projectNo,
            Long initiatorId,
            String initiatorName,
            Long respondentId,
            String respondentName,
            String reason,
            String detail,
            BigDecimal claimAmount,
            String status,
            String statusLabel,
            String resolution,
            BigDecimal refundAmount,
            BigDecimal releaseAmount,
            BigDecimal feeAmount,
            String adminNote,
            LocalDateTime createdAt,
            LocalDateTime resolvedAt) {}
}
