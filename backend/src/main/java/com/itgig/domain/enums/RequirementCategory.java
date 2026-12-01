package com.itgig.domain.enums;

/** SPEC §3 需求分类（中文标签逐字对齐）。 */
public enum RequirementCategory {
    WEB("网站开发"),
    APP("移动应用"),
    UI("UI设计"),
    API("接口与后端"),
    DATA("数据分析"),
    AI("人工智能"),
    OPS("运维部署"),
    OTHER("其他");

    private final String label;

    RequirementCategory(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
