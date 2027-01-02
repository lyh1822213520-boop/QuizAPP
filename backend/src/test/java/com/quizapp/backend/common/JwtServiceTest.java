package com.quizapp.backend.common;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** JWT 签发 / 校验单元测试（不启动 Spring 容器） */
class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-0123456789-abcdefghijklmnopqrstuvwxyz";

    private final JwtService jwtService = new JwtService(SECRET, 168);

    @Test
    void issue_thenParse_returnsUserId() {
        String token = jwtService.issue(42L);
        assertNotNull(token);
        assertEquals(3, token.split("\\.").length, "JWT 应有三段 header.payload.signature");
        assertEquals(42L, jwtService.parseUserId(token));
    }

    @Test
    void tamperedSignature_isRejected() {
        String token = jwtService.issue(1L);
        int idx = token.length() - 4;
        char c = token.charAt(idx);
        String tampered = token.substring(0, idx) + (c == 'A' ? 'B' : 'A') + token.substring(idx + 1);
        assertNull(jwtService.parseUserId(tampered));
    }

    @Test
    void tokenSignedWithAnotherKey_isRejected() {
        JwtService other = new JwtService("another-secret-0123456789-abcdefghijklmnopqrstuvwxyz", 168);
        assertNull(jwtService.parseUserId(other.issue(1L)));
    }

    @Test
    void expiredToken_isRejected() {
        String expired = Jwts.builder()
                .subject("1")
                .issuedAt(new Date(System.currentTimeMillis() - 60_000))
                .expiration(new Date(System.currentTimeMillis() - 1_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();
        assertNull(jwtService.parseUserId(expired));
    }

    @Test
    void malformedOrBlankToken_isRejected() {
        assertNull(jwtService.parseUserId("not-a-jwt"));
        assertNull(jwtService.parseUserId(""));
        assertNull(jwtService.parseUserId(null));
    }

    @Test
    void secretMissingOrTooShort_failsFast() {
        assertThrows(IllegalStateException.class, () -> new JwtService("", 168));
        assertThrows(IllegalStateException.class, () -> new JwtService("too-short", 168));
        assertThrows(IllegalStateException.class, () -> new JwtService(SECRET, 0));
        assertDoesNotThrow(() -> new JwtService(SECRET, 168));
    }
}
