package com.quizapp.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.quizapp.backend.common.BizException;
import com.quizapp.backend.common.ErrorCode;
import com.quizapp.backend.dto.RegisterRequest;
import com.quizapp.backend.entity.User;
import com.quizapp.backend.mapper.UserMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * 用户业务：注册（D4）、登录（D5 补充）。
 */
@Service
public class UserService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserMapper userMapper, PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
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
}
