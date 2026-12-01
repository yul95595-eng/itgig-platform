package com.itgig.domain.enums;

/** SPEC §3 账本流水类型。 */
public enum TransactionType {
    RECHARGE("充值"),
    WITHDRAW("提现出金"),
    WITHDRAW_HOLD("提现冻结"),
    WITHDRAW_REJECT_RETURN("提回退回"),
    ESCROW_FREEZE("托管冻结"),
    ESCROW_RELEASE("托管释放"),
    PLATFORM_FEE("平台服务费"),
    SETTLE_INCOME("结算收入"),
    REFUND("退款"),
    ADJUST("系统调整");

    private final String label;

    TransactionType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
