package com.itgig.domain.enums;

/** SPEC §3 会话类型：需求咨询会话与项目协作会话。 */
public enum ConversationType {
    REQUIREMENT("需求会话"),
    PROJECT("项目会话");

    private final String label;

    ConversationType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
