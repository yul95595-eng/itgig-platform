package com.itgig.domain.enums;

import java.util.EnumSet;
import java.util.Set;

/**
 * SPEC §3/§5.1 项目状态 + 内置状态机（中文标签逐字对齐）：
 * PENDING_FUNDING → IN_PROGRESS（托管付款）/ CANCELLED（未付款取消）
 * IN_PROGRESS → DELIVERED（提交交付物）/ CANCELLED / DISPUTED
 * DELIVERED → REVISION（要求修改）/ COMPLETED（验收放款）/ DISPUTED
 * REVISION → DELIVERED（重新提交）/ CANCELLED / DISPUTED
 * DISPUTED → COMPLETED / CANCELLED（管理员仲裁分账）
 */
public enum ProjectStatus {
    PENDING_FUNDING("待托管付款"),
    IN_PROGRESS("进行中"),
    DELIVERED("已交付待验收"),
    REVISION("需修改"),
    COMPLETED("已完成"),
    CANCELLED("已取消"),
    DISPUTED("纠纷中");

    private final String label;

    ProjectStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    private static final Set<ProjectStatus> NONE = EnumSet.noneOf(ProjectStatus.class);

    public Set<ProjectStatus> allowedTransitions() {
        return switch (this) {
            case PENDING_FUNDING -> EnumSet.of(IN_PROGRESS, CANCELLED);
            case IN_PROGRESS -> EnumSet.of(DELIVERED, DISPUTED, CANCELLED);
            case DELIVERED -> EnumSet.of(REVISION, COMPLETED, DISPUTED);
            case REVISION -> EnumSet.of(DELIVERED, DISPUTED, CANCELLED);
            case DISPUTED -> EnumSet.of(COMPLETED, CANCELLED);
            default -> NONE;
        };
    }

    public boolean canTransitTo(ProjectStatus target) {
        return allowedTransitions().contains(target);
    }
}
