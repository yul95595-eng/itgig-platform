package com.itgig.domain.enums;

/** SPEC §11.3 充值订单状态（AMENDMENT v2.1 新增枚举）。 */
public enum RechargeOrderStatus {
    PENDING("待支付"),
    PAID("已到账"),
    REJECTED("已驳回"),
    CLOSED("已关闭");

    private final String label;

    RechargeOrderStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
