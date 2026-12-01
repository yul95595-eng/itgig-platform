package com.itgig.domain.enums;

/** SPEC §3/§5.6 提现单状态。 */
public enum WithdrawStatus {
    PENDING("待审核"),
    APPROVED("已通过"),
    REJECTED("已驳回");

    private final String label;

    WithdrawStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
