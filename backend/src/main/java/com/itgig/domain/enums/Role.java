package com.itgig.domain.enums;

/** SPEC §3 角色。一个账号可同时拥有 CLIENT 与 DEVELOPER。 */
public enum Role {
    CLIENT("需求方"),
    DEVELOPER("接单方"),
    ADMIN("管理员");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
