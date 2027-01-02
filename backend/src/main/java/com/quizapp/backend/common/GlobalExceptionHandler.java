package com.quizapp.backend.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 全局异常处理：所有异常在这里转成统一返回体 {@link R}，HTTP 状态码与业务码保持一致。
 * <ul>
 *     <li>业务异常 {@link BizException} → 原样返回 code / msg</li>
 *     <li>参数校验失败（{@code @Valid}，{@link BindException}）→ 40001 + 第一条校验失败的提示</li>
 *     <li>JSON 解析失败 / 缺少查询参数 / 参数类型不匹配 → 40001</li>
 *     <li>其余未捕获异常 → 500，日志记录完整堆栈，响应不暴露内部细节</li>
 * </ul>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BizException.class)
    public ResponseEntity<R<Void>> handleBiz(BizException e) {
        return build(e.getCode(), e.getMessage());
    }

    /** 同时覆盖 @RequestBody 上的 MethodArgumentNotValidException（它是 BindException 的子类） */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<R<Void>> handleValidation(BindException e) {
        FieldError fieldError = e.getBindingResult().getFieldError();
        String msg = fieldError != null && fieldError.getDefaultMessage() != null
                ? fieldError.getDefaultMessage()
                : "参数错误";
        return build(ErrorCode.BAD_REQUEST, msg);
    }

    /**
     * 唯一索引兜底：并发注册同一用户名时，「先查再插」可能都查不到，最终由数据库唯一索引拦下，
     * 转成 409 与查重失败的返回保持一致。
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<R<Void>> handleDuplicateKey(DuplicateKeyException e) {
        return build(ErrorCode.CONFLICT, "用户名已存在");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<R<Void>> handleNotReadable(HttpMessageNotReadableException e) {
        return build(ErrorCode.BAD_REQUEST, "请求体格式错误，请检查 JSON");
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<R<Void>> handleMissingParam(MissingServletRequestParameterException e) {
        return build(ErrorCode.BAD_REQUEST, "缺少必填参数：" + e.getParameterName());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<R<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return build(ErrorCode.BAD_REQUEST, "参数类型错误：" + e.getName());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<R<Void>> handleUnexpected(Exception e) {
        log.error("未捕获异常", e);
        return build(ErrorCode.SERVER_ERROR, "服务器内部错误，请稍后再试");
    }

    private ResponseEntity<R<Void>> build(int code, String msg) {
        return ResponseEntity.status(toHttpStatus(code)).body(R.fail(code, msg));
    }

    private HttpStatus toHttpStatus(int code) {
        return switch (code) {
            case ErrorCode.BAD_REQUEST -> HttpStatus.BAD_REQUEST;
            case ErrorCode.UNAUTHORIZED -> HttpStatus.UNAUTHORIZED;
            case ErrorCode.CONFLICT -> HttpStatus.CONFLICT;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
    }
}
