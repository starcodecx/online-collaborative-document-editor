package com.bishe.collabdoc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.bishe.collabdoc.entity.User;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserMapper extends BaseMapper<User> {
    @Select("select * from users where username = #{username} limit 1")
    User findByUsername(String username);

    @Select("select * from users where username = #{keyword} or email = #{keyword} limit 1")
    User findByUsernameOrEmail(String keyword);
}
