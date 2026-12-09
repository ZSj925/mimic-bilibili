package zsj.bilibilicommon.result;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 统一错误码。
 * 编码规则：5 位数字，首位表示域 —— 1 用户、2 视频、3 互动、4 通用客户端错误、5 服务端错误。
 */
@Getter
@RequiredArgsConstructor
public enum ResultCode {

    SUCCESS(0, "ok", 200),

    // ==================== 4xxxx 通用客户端错误 ====================
    PARAM_ERROR(40000, "请求参数不合法", 400),
    PARAM_MISSING(40001, "缺少必要参数", 400),
    PARAM_TYPE_ERROR(40002, "参数类型不正确", 400),
    BODY_NOT_READABLE(40003, "请求体格式错误", 400),
    NOT_LOGIN(40100, "请先登录", 401),
    FORBIDDEN(40300, "没有权限执行该操作", 403),
    ACCOUNT_DISABLED(40301, "账号已被封禁", 403),
    NOT_FOUND(40400, "请求的资源不存在", 404),
    METHOD_NOT_ALLOWED(40500, "请求方法不支持", 405),
    NOT_ACCEPTABLE(40600, "无法返回客户端接受的格式", 406),
    CONFLICT(40900, "数据已存在，请勿重复提交", 409),
    DATA_INTEGRITY(40901, "数据不完整或违反约束", 409),
    PAYLOAD_TOO_LARGE(41300, "上传内容过大", 413),
    MEDIA_TYPE_NOT_SUPPORTED(41500, "不支持的 Content-Type", 415),

    // ==================== 5xxxx 服务端错误 ====================
    SERVER_ERROR(50000, "服务器开小差了，请稍后再试", 500),
    SERVICE_BUSY(50300, "系统繁忙，请稍后重试", 503),

    // ==================== 1xxxx 用户域业务码 ====================
    USERNAME_EXISTS(10001, "用户名已被占用", 409),
    USER_NOT_FOUND(10002, "用户不存在", 404),
    PASSWORD_ERROR(10003, "用户名或密码错误", 401),
    ACCOUNT_BANNED(10004, "账号已被封禁", 403),

    // ==================== 2xxxx 视频域业务码 ====================
    CATEGORY_NOT_FOUND(20001, "分区不存在", 404),
    VIDEO_NOT_FOUND(20002, "视频不存在", 404),
    DANMAKU_NOT_FOUND(20003, "弹幕不存在", 404),
    COMMENT_NOT_FOUND(20004, "评论不存在", 404),
    COMMENT_REPLY_LIMIT(20005, "只能回复一级评论", 400),

    // ==================== 3xxxx 互动域业务码 ====================
    INTERACTION_VIDEO_NOT_FOUND(30001, "视频不存在", 404),
    COIN_NOT_ENOUGH(30002, "硬币余额不足", 400),
    COIN_LIMIT_EXCEEDED(30003, "该视频投币数已达上限", 400);

    private final int code;
    private final String message;
    private final int httpStatus;
}