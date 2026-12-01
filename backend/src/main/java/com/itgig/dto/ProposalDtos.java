package com.itgig.dto;

import com.itgig.domain.enums.ProposalStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * SPEC §6.4 投标相关 DTO。
 * 规则见 §5.5：实名门槛(2003)、不可自投(4007)、一人一标(4005 幂等更新)。
 */
public final class ProposalDtos {

    private ProposalDtos() {}

    /** 拒绝投标请求（§6.4 POST /api/proposals/{id}/reject，body `{reason?}` 可缺省） */
    public record RejectProposalRequest(@Size(max = 500) String reason) {}

    /** 创建/更新投标请求（POST /api/requirements/{id}/proposals，JSON body） */
    public record CreateProposalRequest(
            @NotNull @DecimalMin("0.01") BigDecimal price,
            @NotNull @Min(1) Integer deliveryDays,
            @NotBlank @Size(max = 2000) String coverLetter,
            @Size(max = 255) String portfolioUrl) {}

    /** 投标视图（§6.4 ProposalView），developer 内嵌简要卡片 */
    public record ProposalView(
            Long id,
            Long requirementId,
            String requirementTitle,
            BigDecimal price,
            Integer deliveryDays,
            String coverLetter,
            String portfolioUrl,
            ProposalStatus status,
            String statusLabel,
            LocalDateTime decidedAt,
            LocalDateTime createdAt,
            UserDtos.UserBrief developer) {}
}
