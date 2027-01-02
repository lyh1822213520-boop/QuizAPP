package com.quizapp.backend.controller;

import com.quizapp.backend.common.R;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 健康检查：确认服务已启动、端口是 8080（不是 AI 代理的 8787）。
 */
@RestController
@RequestMapping("/api")
public class PingController {

    @GetMapping("/ping")
    public R<String> ping() {
        return R.ok("pong");
    }
}
