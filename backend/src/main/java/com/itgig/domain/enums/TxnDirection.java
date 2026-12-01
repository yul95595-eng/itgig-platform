package com.itgig.domain.enums;

/** SPEC §4.9 账本方向：IN / OUT。 */
public enum TxnDirection {
    IN("流入"),
    OUT("流出");

    private final String label;

    TxnDirection(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
