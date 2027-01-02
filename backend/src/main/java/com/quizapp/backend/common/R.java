package com.quizapp.backend.common;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import lombok.Getter;

/**
 * 统一返回体：{@code {"code":0,"msg":"ok","data":...}}。
 *
 * @param <T> 业务数据类型；失败或没有数据时为 {@code null}
 */
@Getter
@JsonPropertyOrder({"code", "msg", "data"})
public class R<T> {

    private final int code;
    private final String msg;
    private final T data;

    private R(int code, String msg, T data) {
        this.code = code;
        this.msg = msg;
        this.data = data;
    }

    /** 成功并携带数据 */
    public static <T> R<T> ok(T data) {
        return new R<>(ErrorCode.SUCCESS, "ok", data);
    }

    /** 成功但无数据 */
    public static R<Void> ok() {
        return new R<>(ErrorCode.SUCCESS, "ok", null);
    }

    /** 失败：code 见 {@link ErrorCode}，msg 为中文可读原因 */
    public static <T> R<T> fail(int code, String msg) {
        return new R<>(code, msg, null);
    }
}
