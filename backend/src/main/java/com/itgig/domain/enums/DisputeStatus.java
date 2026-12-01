package com.itgig.domain.enums;

/** SPEC §3 纠纷状态。 */
public enum DisputeStatus {
    OPEN("仲裁中"),
    RESOLVED("已裁决"),
    WITHDRAWN("已撤回");

    private final String label;

    DisputeStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
