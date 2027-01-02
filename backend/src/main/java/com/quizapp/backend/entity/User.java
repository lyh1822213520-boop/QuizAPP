package com.quizapp.backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户表实体，对应 {@code t_user}。
 * <p>{@code password} 存 BCrypt 密文（60 字符左右），任何接口都不得把本对象直接返回给客户端。</p>
 */
@Data
@TableName("t_user")
public class User {

    /** 自增主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 用户名，唯一（uk_username），4–20 位字母 / 数字 / 下划线 */
    private String username;

    /** BCrypt 密文，如 $2a$10$... */
    private String password;

    /** 昵称，可为 null */
    private String nickname;

    /** 创建时间（数据库默认 CURRENT_TIMESTAMP） */
    private LocalDateTime createdAt;
}
