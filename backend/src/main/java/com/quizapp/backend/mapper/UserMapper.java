package com.quizapp.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.quizapp.backend.entity.User;

/**
 * {@code t_user} 表的 Mapper：继承 MyBatis-Plus 的 {@link BaseMapper} 获得基础 CRUD，不写 XML。
 * <p>由启动类上的 {@code @MapperScan("com.quizapp.backend.mapper")} 扫描注册。</p>
 */
public interface UserMapper extends BaseMapper<User> {
}
