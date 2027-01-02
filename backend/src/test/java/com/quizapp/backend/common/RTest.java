package com.quizapp.backend.common;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** 统一返回体的纯单元测试（不启动 Spring 容器，不依赖数据库） */
class RTest {

    @Test
    void okCarriesData() {
        R<String> r = R.ok("pong");
        assertEquals(ErrorCode.SUCCESS, r.getCode());
        assertEquals("ok", r.getMsg());
        assertEquals("pong", r.getData());
    }

    @Test
    void okWithoutData() {
        R<Void> r = R.ok();
        assertEquals(0, r.getCode());
        assertEquals("ok", r.getMsg());
        assertNull(r.getData());
    }

    @Test
    void failCarriesCodeAndMessage() {
        R<Void> r = R.fail(ErrorCode.CONFLICT, "用户名已存在");
        assertEquals(409, r.getCode());
        assertEquals("用户名已存在", r.getMsg());
        assertNull(r.getData());
    }
}
