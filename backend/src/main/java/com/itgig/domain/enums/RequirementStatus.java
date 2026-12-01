package com.itgig.domain.enums;

import java.util.EnumSet;
import java.util.Set;

/**
 * SPEC §3/§5.1 需求状态 + 内置状态机。
 * PENDING_REVIEW --审核--> OPEN / REJECTED
 * OPEN --选标成交--> ASSIGNED；OPEN --客户撤回--> CANCELLED
 * ASSIGNED --项目完成--> COMPLETED；ASSIGNED --项目取消--> CANCELLED
 */
public enum RequirementStatus {
    PENDING_REVIEW("待审核"),
    OPEN("招募中"),
    ASSIGNED("已成交"),
    COMPLETED("已完成"),
    CANCELLED("已取消"),
    REJECTED("审核未通过");

    private final String label;

    RequirementStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    private static final Set<RequirementStatus> NONE = EnumSet.noneOf(RequirementStatus.class);

    /** 合法流转集合，集中定义；Service 只调用、不重复写 if（SPEC §5.1）。 */
    public Set<RequirementStatus> allowedTransitions() {
        return switch (this) {
            case PENDING_REVIEW -> EnumSet.of(OPEN, REJECTED);
            case OPEN -> EnumSet.of(ASSIGNED, CANCELLED);
            case ASSIGNED -> EnumSet.of(COMPLETED, CANCELLED);
            default -> NONE;
        };
    }

    public boolean canTransitTo(RequirementStatus target) {
        return allowedTransitions().contains(target);
    }
}
