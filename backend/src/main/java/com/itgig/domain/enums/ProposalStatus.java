package com.itgig.domain.enums;

/** SPEC §3 投标状态。 */
public enum ProposalStatus {
    SUBMITTED("已提交"),
    ACCEPTED("已中选"),
    REJECTED("未中选"),
    WITHDRAWN("已撤回");

    private final String label;

    ProposalStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
