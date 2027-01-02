package com.quizapp.backend.common;

/**
 * 业务异常：业务层遇到「可预期」的失败（参数不对、用户名已存在、未登录等）时抛出，
 * 由 {@link GlobalExceptionHandler} 统一转成 {@link R} 返回，HTTP 状态码与业务码对应。
 */
public class BizException extends RuntimeException {

    private final int code;

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }

    /** 默认按 40001 参数错误处理 */
    public BizException(String message) {
        this(ErrorCode.BAD_REQUEST, message);
    }

    public int getCode() {
        return code;
    }
}
