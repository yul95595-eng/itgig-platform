package com.itgig.domain.enums;

/** SPEC §3 提现/充值渠道。 */
public enum WithdrawMethod {
    ALIPAY("支付宝"),
    WECHAT("微信"),
    BANK("银行卡");

    private final String label;

    WithdrawMethod(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
