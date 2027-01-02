package com.quizapp.backend.service;

import com.quizapp.backend.common.BizException;
import com.quizapp.backend.common.ErrorCode;
import com.quizapp.backend.common.JwtService;
import com.quizapp.backend.dto.LoginRequest;
import com.quizapp.backend.dto.LoginResponse;
import com.quizapp.backend.dto.RegisterRequest;
import com.quizapp.backend.dto.UserProfileResponse;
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

/** 用户业务单元测试（Mock Mapper，真实 BCrypt 与 JWT） */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final String JWT_SECRET = "unit-test-secret-0123456789-abcdefghijklmnopqrstuvwxyz";

    @Mock
    private UserMapper userMapper;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private final JwtService jwtService = new JwtService(JWT_SECRET, 168);

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(userMapper, passwordEncoder, jwtService);
    }

    private User storedUser() {
        User user = new User();
        user.setId(1L);
        user.setUsername("lyh_test");
        user.setNickname("小明");
        user.setPassword(passwordEncoder.encode("secret123"));
        return user;
    }

    // ---------- 注册 ----------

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

    // ---------- 登录 ----------

    @Test
    void login_returnsTokenAndNickname() {
        when(userMapper.selectOne(any())).thenReturn(storedUser());

        LoginRequest request = new LoginRequest();
        request.setUsername("lyh_test");
        request.setPassword("secret123");

        LoginResponse response = userService.login(request);

        assertEquals("小明", response.nickname());
        // 签发的 token 能被同一密钥验证，且 subject 是用户 id
        assertEquals(1L, jwtService.parseUserId(response.token()));
    }

    @Test
    void login_wrongPassword_isUnauthorized_withGenericMessage() {
        when(userMapper.selectOne(any())).thenReturn(storedUser());

        LoginRequest request = new LoginRequest();
        request.setUsername("lyh_test");
        request.setPassword("wrong123");

        BizException ex = assertThrows(BizException.class, () -> userService.login(request));
        assertEquals(ErrorCode.UNAUTHORIZED, ex.getCode());
        assertEquals("用户名或密码错误", ex.getMessage());
    }

    @Test
    void login_unknownUser_sameGenericMessage() {
        when(userMapper.selectOne(any())).thenReturn(null);

        LoginRequest request = new LoginRequest();
        request.setUsername("no_such_user");
        request.setPassword("secret123");

        BizException ex = assertThrows(BizException.class, () -> userService.login(request));
        assertEquals(ErrorCode.UNAUTHORIZED, ex.getCode());
        assertEquals("用户名或密码错误", ex.getMessage());
    }

    // ---------- 当前用户 ----------

    @Test
    void profile_returnsInfoWithoutPassword() {
        when(userMapper.selectById(1L)).thenReturn(storedUser());

        UserProfileResponse profile = userService.profile(1L);

        assertEquals(1L, profile.id());
        assertEquals("lyh_test", profile.username());
        assertEquals("小明", profile.nickname());
    }

    @Test
    void profile_deletedUser_isUnauthorized() {
        when(userMapper.selectById(2L)).thenReturn(null);

        BizException ex = assertThrows(BizException.class, () -> userService.profile(2L));
        assertEquals(ErrorCode.UNAUTHORIZED, ex.getCode());
        assertEquals("登录已过期，请重新登录", ex.getMessage());
    }
}
