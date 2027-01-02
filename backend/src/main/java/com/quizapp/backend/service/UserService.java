package com.quizapp.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.quizapp.backend.common.BizException;
import com.quizapp.backend.common.ErrorCode;
import com.quizapp.backend.common.JwtService;
import com.quizapp.backend.dto.LoginRequest;
import com.quizapp.backend.dto.LoginResponse;
import com.quizapp.backend.dto.RegisterRequest;
import com.quizapp.backend.dto.UserProfileResponse;
import com.quizapp.backend.entity.User;
import com.quizapp.backend.mapper.UserMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * 用户业务：注册、登录、当前用户信息。
 */
@Service
public class UserService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public UserService(UserMapper userMapper, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    /**
     * 注册新用户：查重 → BCrypt 加密 → 写入 t_user → 返回自增 id。
     * <p>并发下「先查再插」可能同时通过，最终由 {@code t_user.uk_username} 唯一索引兜底：
     * 数据库抛出的 {@code DuplicateKeyException} 由全局异常处理器转成 409。</p>
     */
    public Long register(RegisterRequest request) {
        String username = request.getUsername().trim();
        Long existing = userMapper.selectCount(
                new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (existing != null && existing > 0) {
            throw new BizException(ErrorCode.CONFLICT, "用户名已存在");
        }

        User user = new User();
        user.setUsername(username);
        // 只保存 BCrypt 密文（$2a$10$...），明文密码不落库、不进日志
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        String nickname = request.getNickname() == null ? null : request.getNickname().trim();
        user.setNickname(nickname == null || nickname.isEmpty() ? null : nickname);

        userMapper.insert(user);
        return user.getId();
    }

    /**
     * 登录：查用户 → BCrypt 校验 → 签发 JWT → 返回 token 与昵称。
     * <p>用户不存在与密码错误统一返回 401「用户名或密码错误」，不暴露用户名是否存在。</p>
     */
    public LoginResponse login(LoginRequest request) {
        String username = request.getUsername().trim();
        User user = userMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        String token = jwtService.issue(user.getId());
        return new LoginResponse(token, user.getNickname());
    }

    /** 当前登录用户信息（/api/user/me）；token 有效但用户已不存在时按登录失效处理 */
    public UserProfileResponse profile(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "登录已过期，请重新登录");
        }
        return new UserProfileResponse(user.getId(), user.getUsername(), user.getNickname());
    }
}
