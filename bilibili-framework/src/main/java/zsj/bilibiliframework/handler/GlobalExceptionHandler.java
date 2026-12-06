package zsj.bilibiliframework.handler;

import cn.dev33.satoken.exception.NotLoginException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import zsj.bilibilicommon.exception.BusinessException;
import zsj.bilibilicommon.result.Result;
import zsj.bilibilicommon.result.ResultCode;

/**
 * 全局异常处理类。
 *
 * <p>响应体统一是 {@link Result}，同时把 HTTP 状态码设为错误码枚举里定义的值，
 * 前端拦截器按 HTTP 状态判断登录失效，业务提示读 message。</p>
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * 未登录
     */
    @ExceptionHandler(NotLoginException.class)
    public ResponseEntity<Result<Void>> handleNotLogin(NotLoginException e) {
        return build(ResultCode.NOT_LOGIN, ResultCode.NOT_LOGIN.getMessage());
    }

    /**
     * 业务异常：使用枚举里定义好的业务码
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Result<Void>> handleBusiness(BusinessException e) {
        return build(e.getResultCode(), e.getMessage());
    }

    /**
     * @Valid 参数校验失败：取第一条错误信息返回
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Result<Void>> handleValid(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .findFirst()
                .orElse("参数不合法");
        return build(ResultCode.PARAM_ERROR, message);
    }

    /**
     * 缺少必填请求参数，例如 /upload 不带 type
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Result<Void>> handleMissingParam(MissingServletRequestParameterException e) {
        return build(ResultCode.PARAM_MISSING, "缺少必要参数：" + e.getParameterName());
    }

    /**
     * 缺少 multipart 文件字段，例如 /upload 不带 file
     */
    @ExceptionHandler({MissingServletRequestPartException.class, MultipartException.class})
    public ResponseEntity<Result<Void>> handleMissingPart(Exception e) {
        return build(ResultCode.PARAM_ERROR, "没有文件，请用 form-data 上传 file 字段");
    }

    /**
     * 路径/查询参数类型错误，例如 /videos/abc 的 id 不是数字
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Result<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return build(ResultCode.PARAM_TYPE_ERROR, "参数类型不正确：" + e.getName());
    }

    /**
     * 请求体格式错误，例如 JSON 语法错误
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Result<Void>> handleNotReadable(HttpMessageNotReadableException e) {
        return build(ResultCode.BODY_NOT_READABLE, ResultCode.BODY_NOT_READABLE.getMessage());
    }

    /**
     * 上传文件超过 Spring 的 multipart 上限
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Result<Void>> handleMaxUpload(MaxUploadSizeExceededException e) {
        return build(ResultCode.PAYLOAD_TOO_LARGE, ResultCode.PAYLOAD_TOO_LARGE.getMessage());
    }

    /**
     * 兜底：未预料到的异常，记日志但不把堆栈暴露给客户端
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleException(Exception e) {
        log.error("未处理的异常", e);
        return build(ResultCode.SERVER_ERROR, ResultCode.SERVER_ERROR.getMessage());
    }

    /**
     * 组装响应：业务码 + 对应的 HTTP 状态码
     */
    private ResponseEntity<Result<Void>> build(ResultCode resultCode, String message) {
        HttpStatus status = HttpStatus.resolve(resultCode.getHttpStatus());
        return ResponseEntity.status(status != null ? status : HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Result.fail(resultCode.getCode(), message));
    }
}
