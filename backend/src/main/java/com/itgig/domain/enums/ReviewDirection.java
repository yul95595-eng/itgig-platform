package com.itgig.domain.enums;

/** SPEC §3 评价方向（双向互评）。 */
public enum ReviewDirection {
    CLIENT_TO_DEVELOPER("客户评价开发者"),
    DEVELOPER_TO_CLIENT("开发者评价客户");

    private final String label;

    ReviewDirection(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
