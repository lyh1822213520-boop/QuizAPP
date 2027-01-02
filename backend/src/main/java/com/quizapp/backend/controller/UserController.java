package com.quizapp.backend.controller;

import com.quizapp.backend.common.R;
import com.quizapp.backend.dto.RegisterRequest;
import com.quizapp.backend.dto.RegisterResponse;
import com.quizapp.backend.service.UserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户接口：注册（D4）、登录（D5）。
 */
@RestController
@RequestMapping("/api/user")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    /**
     * 注册：{@code POST /api/user/register}，请求体 {@code {username, password, nickname}}。
     * 成功返回 {@code {id}}；参数不合法 40001；重名 409。
     */
    @PostMapping("/register")
    public R<RegisterResponse> register(@Valid @RequestBody RegisterRequest request) {
        Long id = userService.register(request);
        return R.ok(new RegisterResponse(id));
    }
}
