package com.quizapp.backend;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * QuizApp 后端启动类（端口 8080）。
 * <p>注意：AI 对话代理在仓库根目录的 {@code server/}（Node，8787），两者互不干扰。</p>
 */
@SpringBootApplication
@MapperScan("com.quizapp.backend.mapper")
public class BackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(BackendApplication.class, args);
    }
}
