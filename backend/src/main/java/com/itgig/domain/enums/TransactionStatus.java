package com.itgig.domain.enums;

/** SPEC §3 流水状态。 */
public enum TransactionStatus {
    PENDING("处理中"),
    SUCCESS("成功"),
    FAILED("失败");

    private final String label;

    TransactionStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
