package com.itgig.dto;

import com.itgig.domain.enums.RequirementCategory;
import com.itgig.domain.enums.RequirementStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * SPEC §6.3 需求（招标）相关 DTO。
 * 响应字段名严格等于 SPEC（小驼峰），写接口一律 JSON body。
 */
public final class RequirementDtos {

    private RequirementDtos() {}

    /** 发布需求请求（§6.3 POST /api/requirements） */
    public record PublishRequirementRequest(
            @NotBlank @Size(max = 100) String title,
            @NotBlank String description,
            @NotNull RequirementCategory category,
            List<String> skillTags,
            @NotNull @DecimalMin("0.00") BigDecimal budgetMin,
            @NotNull @DecimalMin("0.00") BigDecimal budgetMax,
            @Min(1) Integer expectedDays,
            LocalDate deadline) {

        public void validateBudget() {
            if (budgetMax != null && budgetMin != null && budgetMax.compareTo(budgetMin) < 0) {
                throw new IllegalArgumentException("预算上限不得小于下限");
            }
        }
    }

    /** 编辑需求请求（仅 PENDING_REVIEW / OPEN 可编辑，作者本人） */
    public record UpdateRequirementRequest(
            @Size(max = 100) String title,
            String description,
            RequirementCategory category,
            List<String> skillTags,
            @DecimalMin("0.00") BigDecimal budgetMin,
            @DecimalMin("0.00") BigDecimal budgetMax,
            @Min(1) Integer expectedDays,
            LocalDate deadline) {}

    /** 取消需求 / 关闭需求（reason 可选） */
    public record CancelRequest(@Size(max = 255) String reason) {}

    /** 管理端审核需求（approve=false 时必须填 reason） */
    public record ReviewRequirementRequest(boolean approve, @Size(max = 255) String reason) {}

    /**
     * 需求视图（§6.3 RequirementView）。
     * canBid：当前登录者是否可投标（OPEN + 非本人发布 + 具备 DEVELOPER 角色）；
     * canManage：是否作者本人；disputeReason 仅 REJECTED 时非空。
     */
    public record RequirementView(
            Long id,
            String title,
            String description,
            RequirementCategory category,
            String categoryLabel,
            List<String> skillTags,
            BigDecimal budgetMin,
            BigDecimal budgetMax,
            Integer expectedDays,
            LocalDate deadline,
            RequirementStatus status,
            String statusLabel,
            Integer viewCount,
            Integer bidCount,
            Long acceptedProposalId,
            LocalDateTime createdAt,
            LocalDateTime publishedAt,
            UserDtos.UserBrief client,
            boolean canBid,
            boolean canManage,
            String disputeReason) {}
}
