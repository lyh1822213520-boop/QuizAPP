package com.quizapp.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 注册请求体：{@code {username, password, nickname}}。
 * <p>校验规则见各字段注解；校验失败由全局异常处理器转成 40001。</p>
 */
@Data
public class RegisterRequest {

    @NotBlank(message = "用户名不能为空")
    @Pattern(regexp = "^[A-Za-z0-9_]{4,20}$", message = "用户名长度需为 4–20 位，仅支持字母、数字、下划线")
    private String username;

    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 20, message = "密码长度需为 6–20 位")
    @Pattern(regexp = "^\\S+$", message = "密码不能包含空格")
    private String password;

    @Size(max = 20, message = "昵称最多 20 个字符")
    private String nickname;
}
