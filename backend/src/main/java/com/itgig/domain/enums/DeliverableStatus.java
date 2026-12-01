package com.itgig.domain.enums;

/** SPEC §3 交付物状态。 */
public enum DeliverableStatus {
    PENDING_ACCEPT("待验收"),
    ACCEPTED("已验收"),
    REJECTED_REVISION("要求修改");

    private final String label;

    DeliverableStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
