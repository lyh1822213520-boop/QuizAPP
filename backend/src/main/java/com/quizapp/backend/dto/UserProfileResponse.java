package com.quizapp.backend.dto;

/** 当前登录用户信息（{@code GET /api/user/me}）：不包含密码。 */
public record UserProfileResponse(Long id, String username, String nickname) {
}
