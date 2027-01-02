package com.quizapp.backend.service;

import com.quizapp.backend.common.BizException;
import com.quizapp.backend.common.ErrorCode;
import com.quizapp.backend.dto.RegisterRequest;
import com.quizapp.backend.entity.User;
import com.quizapp.backend.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 注册业务单元测试（Mock Mapper，真实 BCrypt） */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserMapper userMapper;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(userMapper, passwordEncoder);
    }

    @Test
    void register_storesBcryptHash_andTrimsNickname() {
        when(userMapper.selectCount(any())).thenReturn(0L);
        when(userMapper.insert(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(7L);
            return 1;
        });

        RegisterRequest request = new RegisterRequest();
        request.setUsername("lyh_test");
        request.setPassword("secret123");
        request.setNickname("  小明  ");

        Long id = userService.register(request);

        assertEquals(7L, id);
        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userMapper).insert(captor.capture());
        User saved = captor.getValue();
        assertEquals("lyh_test", saved.getUsername());
        assertEquals("小明", saved.getNickname());
        // 明文不落库：库里是 $2a$10$ 开头的 BCrypt 密文，且能通过 matches 校验
        assertNotEquals("secret123", saved.getPassword());
        assertTrue(saved.getPassword().startsWith("$2a$10$"), "应为 BCrypt 密文");
        assertTrue(passwordEncoder.matches("secret123", saved.getPassword()));
    }

    @Test
    void register_rejectsDuplicateUsername_withConflict() {
        when(userMapper.selectCount(any())).thenReturn(1L);

        RegisterRequest request = new RegisterRequest();
        request.setUsername("taken_user");
        request.setPassword("secret123");

        BizException ex = assertThrows(BizException.class, () -> userService.register(request));
        assertEquals(ErrorCode.CONFLICT, ex.getCode());
        assertEquals("用户名已存在", ex.getMessage());
        verify(userMapper, never()).insert(any(User.class));
    }

    @Test
    void register_blankNicknameBecomesNull() {
        when(userMapper.selectCount(any())).thenReturn(0L);
        when(userMapper.insert(any(User.class))).thenAnswer(invocation -> {
            ((User) invocation.getArgument(0)).setId(1L);
            return 1;
        });

        RegisterRequest request = new RegisterRequest();
        request.setUsername("abc_123");
        request.setPassword("secret123");
        request.setNickname("   ");

        userService.register(request);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userMapper).insert(captor.capture());
        assertNull(captor.getValue().getNickname());
    }
}
