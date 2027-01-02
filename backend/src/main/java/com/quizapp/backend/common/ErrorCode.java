package com.quizapp.backend.common;

/**
 * 业务码常量。
 * <ul>
 *     <li>0 成功</li>
 *     <li>40001 参数错误（HTTP 400）</li>
 *     <li>401 未登录 / 认证失败（HTTP 401）</li>
 *     <li>409 资源冲突，如用户名已存在（HTTP 409）</li>
 *     <li>500 服务端异常（HTTP 500）</li>
 * </ul>
 */
public final class ErrorCode {

    public static final int SUCCESS = 0;
    public static final int BAD_REQUEST = 40001;
    public static final int UNAUTHORIZED = 401;
    public static final int CONFLICT = 409;
    public static final int SERVER_ERROR = 500;

    private ErrorCode() {
    }
}
