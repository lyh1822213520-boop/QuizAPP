package com.quizapp.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 密码加密配置：只引入 {@code spring-security-crypto} 使用 BCrypt，
 * 不启用 Spring Security 的过滤器链 / 默认登录页（W1 的鉴权用 D5 的 JWT 拦截器手写）。
 */
@Configuration
public class PasswordConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
