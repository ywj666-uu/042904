package com.yinfa.silverguardian.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yinfa.silverguardian.common.Result;
import com.yinfa.silverguardian.dto.DiaryDTO;
import com.yinfa.silverguardian.entity.Diary;
import com.yinfa.silverguardian.service.DiaryService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;

@Api(tags = "日记管理")
@RestController
@RequestMapping("/api/diary")
public class DiaryController {

    @Resource
    private DiaryService diaryService;

    @ApiOperation("发布日记")
    @PostMapping("/publish")
    public Result<Diary> publishDiary(@Validated @RequestBody DiaryDTO dto) {
        Diary diary = diaryService.publishDiary(dto);
        return Result.success("发布成功", diary);
    }

    @ApiOperation("获取我的日记列表")
    @GetMapping("/my")
    public Result<Page<Diary>> getMyDiaries(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize) {
        Page<Diary> page = diaryService.getMyDiaries(pageNum, pageSize);
        return Result.success(page);
    }

    @ApiOperation("获取公开日记列表")
    @GetMapping("/public")
    public Result<Page<Diary>> getPublicDiaries(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String keyword) {
        Page<Diary> page = diaryService.getPublicDiaries(pageNum, pageSize, keyword);
        return Result.success(page);
    }

    @ApiOperation("获取日记详情")
    @GetMapping("/detail/{id}")
    public Result<Diary> getDiaryDetail(@PathVariable Long id) {
        Diary diary = diaryService.getDiaryDetail(id);
        return Result.success(diary);
    }

    @ApiOperation("更新日记")
    @PutMapping("/update/{id}")
    public Result<Void> updateDiary(
            @PathVariable Long id,
            @RequestBody DiaryDTO dto) {
        diaryService.updateDiary(id, dto);
        return Result.success("更新成功", null);
    }

    @ApiOperation("删除日记")
    @DeleteMapping("/delete/{id}")
    public Result<Void> deleteDiary(@PathVariable Long id) {
        diaryService.deleteDiary(id);
        return Result.success("删除成功", null);
    }

    @ApiOperation("获取指定用户的公开日记列表")
    @GetMapping("/user/{userId}")
    public Result<Page<Diary>> getUserDiaries(
            @PathVariable Long userId,
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize) {
        Page<Diary> page = diaryService.getUserDiaries(userId, pageNum, pageSize);
        return Result.success(page);
    }
}
