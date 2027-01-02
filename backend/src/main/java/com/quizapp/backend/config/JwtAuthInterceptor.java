package com.quizapp.backend.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quizapp.backend.common.ErrorCode;
import com.quizapp.backend.common.JwtService;
import com.quizapp.backend.common.R;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;

/**
 * JWT 鉴权拦截器：校验 {@code Authorization: Bearer <token>}。
 * <ul>
 *     <li>通过：把 userId 写入 request attribute {@link #ATTR_USER_ID}，放行</li>
 *     <li>没带 / 格式不对：401「未登录」</li>
 *     <li>token 无效、签名不对、已过期：401「登录已过期，请重新登录」</li>
 * </ul>
 * 由 {@link WebMvcConfig} 注册到 {@code /api/**}，放行 ping / register / login。
 */
@Component
public class JwtAuthInterceptor implements HandlerInterceptor {

    /** 鉴权通过后写入 request 的属性名：当前登录用户 id（Long） */
    public static final String ATTR_USER_ID = "auth.userId";

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final ObjectMapper objectMapper;

    public JwtAuthInterceptor(JwtService jwtService, ObjectMapper objectMapper) {
        this.jwtService = jwtService;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || header.isBlank() || !header.startsWith(BEARER_PREFIX)) {
            writeUnauthorized(response, "未登录");
            return false;
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        Long userId = jwtService.parseUserId(token);
        if (userId == null) {
            writeUnauthorized(response, "登录已过期，请重新登录");
            return false;
        }
        request.setAttribute(ATTR_USER_ID, userId);
        return true;
    }

    private void writeUnauthorized(HttpServletResponse response, String msg) throws Exception {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(R.fail(ErrorCode.UNAUTHORIZED, msg)));
    }
}
