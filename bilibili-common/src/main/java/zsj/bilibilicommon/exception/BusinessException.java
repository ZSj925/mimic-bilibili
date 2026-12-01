package zsj.bilibilicommon.exception;

import lombok.Getter;
import zsj.bilibilicommon.result.ResultCode;

/**
 * 业务异常：可预期的失败分支，例如用户名已存在、密码错误。
 * 继承 RuntimeException，@Transactional 默认会回滚。
 */
@Getter
public class BusinessException extends RuntimeException {

    private final ResultCode resultCode;

    public BusinessException(ResultCode resultCode) {
        super(resultCode.getMessage());
        this.resultCode = resultCode;
    }

    /** 需要覆盖默认文案时使用 */
    public BusinessException(ResultCode resultCode, String message) {
        super(message);
        this.resultCode = resultCode;
    }
}