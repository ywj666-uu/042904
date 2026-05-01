package com.yinfa.silverguardian.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yinfa.silverguardian.common.Result;
import com.yinfa.silverguardian.dto.ForumPostDTO;
import com.yinfa.silverguardian.entity.ForumPost;
import com.yinfa.silverguardian.service.ForumPostService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;

@Api(tags = "论坛帖子管理")
@RestController
@RequestMapping("/api/forum/post")
public class ForumPostController {

    @Resource
    private ForumPostService forumPostService;

    @ApiOperation("发布帖子")
    @PostMapping("/publish")
    public Result<ForumPost> publishPost(@Validated @RequestBody ForumPostDTO dto) {
        ForumPost post = forumPostService.publishPost(dto);
        return Result.success("发布成功", post);
    }

    @ApiOperation("获取帖子列表")
    @GetMapping("/list")
    public Result<Page<ForumPost>> getPostList(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String keyword) {
        Page<ForumPost> page = forumPostService.getPostList(pageNum, pageSize, category, keyword);
        return Result.success(page);
    }

    @ApiOperation("获取帖子详情")
    @GetMapping("/detail/{id}")
    public Result<ForumPost> getPostDetail(@PathVariable Long id) {
        // 增加浏览量
        forumPostService.incrementViewCount(id);
        ForumPost post = forumPostService.getPostDetail(id);
        return Result.success(post);
    }

    @ApiOperation("更新帖子")
    @PutMapping("/update/{id}")
    public Result<Void> updatePost(
            @PathVariable Long id,
            @RequestBody ForumPostDTO dto) {
        forumPostService.updatePost(id, dto);
        return Result.success("更新成功", null);
    }

    @ApiOperation("删除帖子")
    @DeleteMapping("/delete/{id}")
    public Result<Void> deletePost(@PathVariable Long id) {
        forumPostService.deletePost(id);
        return Result.success("删除成功", null);
    }

    @ApiOperation("获取我的帖子列表")
    @GetMapping("/my")
    public Result<Page<ForumPost>> getMyPosts(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize) {
        Page<ForumPost> page = forumPostService.getMyPosts(pageNum, pageSize);
        return Result.success(page);
    }

    @ApiOperation("点赞/取消点赞帖子")
    @PostMapping("/like/{id}")
    public Result<Void> likePost(
            @PathVariable Long id,
            @RequestParam(defaultValue = "true") boolean like) {
        forumPostService.likePost(id, like);
        return Result.success(like ? "点赞成功" : "取消点赞成功", null);
    }
}
