package com.yinfa.silverguardian.controller;

import com.yinfa.silverguardian.common.Result;
import com.yinfa.silverguardian.dto.UserLoginDTO;
import com.yinfa.silverguardian.dto.UserRegisterDTO;
import com.yinfa.silverguardian.dto.UserUpdateDTO;
import com.yinfa.silverguardian.entity.User;
import com.yinfa.silverguardian.service.UserService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.util.Map;

@Api(tags = "用户管理")
@RestController
@RequestMapping("/api/user")
public class UserController {

    @Resource
    private UserService userService;

    @ApiOperation("用户登录")
    @PostMapping("/login")
    public Result<Map<String, Object>> login(@Validated @RequestBody UserLoginDTO dto) {
        Map<String, Object> result = userService.login(dto);
        return Result.success("登录成功", result);
    }

    @ApiOperation("用户注册")
    @PostMapping("/register")
    public Result<Void> register(@Validated @RequestBody UserRegisterDTO dto) {
        userService.register(dto);
        return Result.success("注册成功", null);
    }

    @ApiOperation("获取当前用户信息")
    @GetMapping("/info")
    public Result<User> getCurrentUser() {
        User user = userService.getCurrentUser();
        return Result.success(user);
    }

    @ApiOperation("更新用户信息")
    @PutMapping("/update")
    public Result<Void> updateUser(@RequestBody UserUpdateDTO dto) {
        userService.updateUser(dto);
        return Result.success("更新成功", null);
    }

    @ApiOperation("修改密码")
    @PutMapping("/password")
    public Result<Void> updatePassword(
            @RequestParam String oldPassword,
            @RequestParam String newPassword) {
        userService.updatePassword(oldPassword, newPassword);
        return Result.success("密码修改成功", null);
    }

    @ApiOperation("获取用户列表（管理员）")
    @GetMapping("/list")
    public Result<com.baomidou.mybatisplus.extension.plugins.pagination.Page<User>> getUserList(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status) {
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<User> page = userService.getUserPage(pageNum, pageSize, keyword, status);
        return Result.success(page);
    }

    @ApiOperation("更新用户状态（管理员）")
    @PutMapping("/status/{userId}")
    public Result<Void> updateStatus(
            @PathVariable Long userId,
            @RequestParam Integer status) {
        userService.updateStatus(userId, status);
        return Result.success("状态更新成功", null);
    }

    @ApiOperation("根据ID获取用户信息")
    @GetMapping("/{userId}")
    public Result<User> getUserById(@PathVariable Long userId) {
        User user = userService.getUserById(userId);
        return Result.success(user);
    }
}
