package com.yinfa.silverguardian.controller;

import com.yinfa.silverguardian.common.Result;
import com.yinfa.silverguardian.dto.GuardianContactDTO;
import com.yinfa.silverguardian.entity.GuardianContact;
import com.yinfa.silverguardian.service.GuardianContactService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.util.List;

@Api(tags = "监护人联系人管理")
@RestController
@RequestMapping("/api/guardian")
public class GuardianContactController {

    @Resource
    private GuardianContactService guardianContactService;

    @ApiOperation("获取我的监护人联系人列表")
    @GetMapping("/list")
    public Result<List<GuardianContact>> getMyContacts() {
        List<GuardianContact> contacts = guardianContactService.getMyContacts();
        return Result.success(contacts);
    }

    @ApiOperation("添加监护人联系人")
    @PostMapping("/add")
    public Result<Void> addContact(@Validated @RequestBody GuardianContactDTO dto) {
        guardianContactService.addContact(dto);
        return Result.success("添加成功", null);
    }

    @ApiOperation("更新监护人联系人")
    @PutMapping("/update/{id}")
    public Result<Void> updateContact(
            @PathVariable Long id,
            @RequestBody GuardianContactDTO dto) {
        guardianContactService.updateContact(id, dto);
        return Result.success("更新成功", null);
    }

    @ApiOperation("删除监护人联系人")
    @DeleteMapping("/delete/{id}")
    public Result<Void> deleteContact(@PathVariable Long id) {
        guardianContactService.deleteContact(id);
        return Result.success("删除成功", null);
    }

    @ApiOperation("设置为主要联系人")
    @PutMapping("/primary/{id}")
    public Result<Void> setPrimaryContact(@PathVariable Long id) {
        guardianContactService.setPrimaryContact(id);
        return Result.success("设置成功", null);
    }
}
