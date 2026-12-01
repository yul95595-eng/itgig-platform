package com.itgig.domain.enums;

/** SPEC §3 纠纷仲裁裁决类型。 */
public enum DisputeResolution {
    REFUND_FULL("全额退款客户"),
    REFUND_PARTIAL("部分退款客户"),
    RELEASE_FULL("全额放款开发者"),
    RELEASE_PARTIAL("部分放款开发者");

    private final String label;

    DisputeResolution(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
