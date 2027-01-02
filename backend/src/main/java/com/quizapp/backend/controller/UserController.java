package com.quizapp.backend.controller;

import com.quizapp.backend.common.R;
import com.quizapp.backend.config.JwtAuthInterceptor;
import com.quizapp.backend.dto.LoginRequest;
import com.quizapp.backend.dto.LoginResponse;
import com.quizapp.backend.dto.RegisterRequest;
import com.quizapp.backend.dto.RegisterResponse;
import com.quizapp.backend.dto.UserProfileResponse;
import com.quizapp.backend.service.UserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户接口：注册、登录、当前登录用户。
 */
@RestController
@RequestMapping("/api/user")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    /**
     * 注册：{@code POST /api/user/register}（无需登录）。
     * 成功返回 {@code {id}}；参数不合法 40001；重名 409。
     */
    @PostMapping("/register")
    public R<RegisterResponse> register(@Valid @RequestBody RegisterRequest request) {
        Long id = userService.register(request);
        return R.ok(new RegisterResponse(id));
    }

    /**
     * 登录：{@code POST /api/user/login}（无需登录）。
     * 成功返回 {@code {token, nickname}}；用户名或密码错误 401。
     */
    @PostMapping("/login")
    public R<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return R.ok(userService.login(request));
    }

    /**
     * 当前登录用户：{@code GET /api/user/me}（需要 {@code Authorization: Bearer <token>}）。
     * 由 {@link JwtAuthInterceptor} 校验 token 后把 userId 写入 request attribute。
     */
    @GetMapping("/me")
    public R<UserProfileResponse> me(@RequestAttribute(JwtAuthInterceptor.ATTR_USER_ID) Long userId) {
        return R.ok(userService.profile(userId));
    }
}
