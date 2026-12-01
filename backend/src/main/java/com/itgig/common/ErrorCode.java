package com.itgig.common;

/**
 * SPEC §6.1 业务错误码表。逐码对齐，并绑定对应 HTTP 状态：
 * 校验失败 400 / 认证 401 / 权限 403 / 未找到 404 / 非法状态流转 409 / 其他 500。
 * （INTERNAL_ERROR(5000) 为未预期异常的兜底码，不在 SPEC 业务码表内。）
 */
public enum ErrorCode {

    VALIDATION_FAILED(1001, "参数校验失败", 400),
    BAD_REQUEST(1002, "请求参数错误", 400),
    UNAUTHORIZED(2001, "未登录或登录状态已失效", 401),
    FORBIDDEN(2002, "没有权限执行该操作", 403),
    REALNAME_REQUIRED(2003, "请先完成实名认证后再投标", 403),
    ACCOUNT_NOT_ACTIVE(2004, "账号状态异常，禁止操作", 403),
    NOT_FOUND(3001, "资源不存在", 404),
    DUPLICATE_USERNAME(4001, "用户名已被占用", 400),
    DUPLICATE_EMAIL(4002, "邮箱已被使用", 400),
    INVALID_CREDENTIALS(4003, "用户名或密码错误", 401),
    ALREADY_BID(4005, "您已投标该需求，可直接编辑已有投标", 409),
    REQUIREMENT_NOT_OPEN(4006, "需求不在可投标状态", 409),
    SELF_BID_FORBIDDEN(4007, "不能投标自己发布的需求", 403),
    PROPOSAL_ALREADY_DECIDED(4008, "该投标已被处理，无法重复操作", 409),
    INVALID_STATE_TRANSITION(5001, "非法的状态流转", 409),
    INSUFFICIENT_BALANCE(5002, "余额不足", 400),
    ESCROW_IMBALANCE(5003, "托管资金不守恒，操作已回滚", 500),
    WITHDRAW_BELOW_MIN(5004, "提现金额低于平台最低限额", 400),
    ALREADY_REVIEWED(5005, "该项目的该方向评价已存在", 409),
    ALREADY_CHECKED_IN(5006, "今日已签到", 409),
    INVALID_RECHARGE_AMOUNT(5007, "充值点数不合法", 400),
    RECHARGE_SANDBOX_DISABLED(5008, "沙箱自助确认已关闭，请联系管理员审核", 409),
    FILE_TOO_LARGE(6001, "文件超过大小限制", 400),
    INTERNAL_ERROR(5000, "系统繁忙，请稍后重试", 500);

    private final int code;
    private final String message;
    private final int httpStatus;

    ErrorCode(int code, String message, int httpStatus) {
        this.code = code;
        this.message = message;
        this.httpStatus = httpStatus;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public int getHttpStatus() {
        return httpStatus;
    }
}
