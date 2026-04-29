package com.yinfa.silverguardian.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yinfa.silverguardian.entity.User;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserMapper extends BaseMapper<User> {
}
