package com.itgig.domain.enums;

/** SPEC §3 通知类型。 */
public enum NotificationType {
    SYSTEM("系统"),
    REQUIREMENT("需求"),
    PROPOSAL("投标"),
    PROJECT("项目"),
    PAYMENT("资金"),
    MESSAGE("消息"),
    REVIEW("评价"),
    ADMIN("平台管理");

    private final String label;

    NotificationType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
