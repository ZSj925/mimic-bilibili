package zsj.bilibilicommon.result;

import lombok.Data;

import java.io.Serializable;

/**
 * 统一响应体，code = 0 表示成功。
 */
@Data
public class Result<T> implements Serializable {

    /**
     * 成功码
     */
    public static final int SUCCESS_CODE = 0;

    /**
     * 业务状态码：0 成功，非 0 失败
     */
    private int code;

    /**
     * 提示信息
     */
    private String message;

    /**
     * 业务数据
     */
    private T data;

    /**
     * 服务端时间戳（毫秒），排查问题时有用
     */
    private long timestamp = System.currentTimeMillis();

    private Result(int code, String message, T data) {
        this.code = code;
        this.message = message;
        this.data = data;
    }

    // ==================== 成功 ====================


    public static <T> Result<T> ok() {
        return new Result<>(SUCCESS_CODE, "ok", null);
    }

    public static <T> Result<T> ok(T data) {
        return new Result<>(SUCCESS_CODE, "ok", data);
    }

    public static <T> Result<T> ok(T data, String message) {
        return new Result<>(SUCCESS_CODE, message, data);
    }

    // ==================== 失败 ====================

    public static <T> Result<T> fail(String message) {
        return new Result<>(-1, message, null);
    }

    public static <T> Result<T> fail(int code, String message) {
        return new Result<>(code, message, null);
    }

    // ==================== 枚举 ====================
    public static <T> Result<T> fail(ResultCode resultCode) {
        return new Result<>(resultCode.getCode(), resultCode.getMessage(), null);
    }

    public static <T> Result<T> fail(ResultCode resultCode, String message) {
        return new Result<>(resultCode.getCode(), message, null);
    }
    /**
     * 判断code状态码是否为 0（是否成功调用）
     *
     * @return
     */
    public boolean isSuccess() {
        return code == SUCCESS_CODE;
    }
}
