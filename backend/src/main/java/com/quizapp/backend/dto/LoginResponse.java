package com.quizapp.backend.dto;

/**
 * 登录成功返回：{@code {token, nickname}}。
 * <p>{@code token} 为 JWT，客户端后续请求放在 {@code Authorization: Bearer <token>} 里。</p>
 */
public record LoginResponse(String token, String nickname) {
}
