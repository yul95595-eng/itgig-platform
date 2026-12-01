package com.itgig.domain.enums;

/** SPEC §3 实名状态。仅 VERIFIED 可投标（§5.5 实名门槛）。 */
public enum RealnameStatus {
    UNVERIFIED("未认证"),
    PENDING("审核中"),
    VERIFIED("已认证"),
    REJECTED("已驳回");

    private final String label;

    RealnameStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
