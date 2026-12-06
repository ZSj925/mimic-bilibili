package zsj.bilibilicommon.exception;

import lombok.Getter;
import zsj.bilibilicommon.result.ResultCode;

/**
 * 业务异常。
 *
 * <p>业务代码直接抛出，由全局异常处理器统一转成 {@link ResultCode} 对应的
 * 业务码 + HTTP 状态码，不需要在 service 里手写 Result.fail。</p>
 */
@Getter
public class BusinessException extends RuntimeException {

    /**
     * 错误码枚举，同时决定响应体的 code 和 HTTP 状态码
     */
    private final ResultCode resultCode;

    public BusinessException(ResultCode resultCode) {
        super(resultCode.getMessage());
        this.resultCode = resultCode;
    }

    /**
     * 需要给出更具体提示时使用，例如“不支持的扩展名：exe”
     */
    public BusinessException(ResultCode resultCode, String message) {
        super(message);
        this.resultCode = resultCode;
    }
}
