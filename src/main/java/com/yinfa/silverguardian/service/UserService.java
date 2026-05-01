package com.yinfa.silverguardian.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yinfa.silverguardian.dto.UserLoginDTO;
import com.yinfa.silverguardian.dto.UserRegisterDTO;
import com.yinfa.silverguardian.dto.UserUpdateDTO;
import com.yinfa.silverguardian.entity.User;

import java.util.Map;

public interface UserService extends IService<User> {

    Map<String, Object> login(UserLoginDTO dto);

    void register(UserRegisterDTO dto);

    User getCurrentUser();

    void updateUser(UserUpdateDTO dto);

    void updatePassword(String oldPassword, String newPassword);

    Page<User> getUserPage(Integer pageNum, Integer pageSize, String keyword, Integer status);

    void updateStatus(Long userId, Integer status);

    User getUserById(Long userId);
}
