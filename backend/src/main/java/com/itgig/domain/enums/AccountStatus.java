package com.itgig.domain.enums;

/** SPEC §2/§3 账号状态。非 ACTIVE 一律拒绝登录与写操作。 */
public enum AccountStatus {
    ACTIVE("正常"),
    FROZEN("已冻结"),
    BANNED("已封禁");

    private final String label;

    AccountStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
