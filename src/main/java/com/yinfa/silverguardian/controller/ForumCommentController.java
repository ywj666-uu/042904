package com.yinfa.silverguardian.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yinfa.silverguardian.common.Result;
import com.yinfa.silverguardian.dto.ForumCommentDTO;
import com.yinfa.silverguardian.entity.ForumComment;
import com.yinfa.silverguardian.service.ForumCommentService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.util.List;

@Api(tags = "论坛评论管理")
@RestController
@RequestMapping("/api/forum/comment")
public class ForumCommentController {

    @Resource
    private ForumCommentService forumCommentService;

    @ApiOperation("发表评论")
    @PostMapping("/add")
    public Result<ForumComment> addComment(@Validated @RequestBody ForumCommentDTO dto) {
        ForumComment comment = forumCommentService.addComment(dto);
        return Result.success("评论成功", comment);
    }

    @ApiOperation("获取帖子的评论列表（一级评论）")
    @GetMapping("/list/{postId}")
    public Result<Page<ForumComment>> getCommentsByPost(
            @PathVariable Long postId,
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize) {
        Page<ForumComment> page = forumCommentService.getCommentsByPost(postId, pageNum, pageSize);
        return Result.success(page);
    }

    @ApiOperation("获取评论的回复列表")
    @GetMapping("/replies/{parentId}")
    public Result<List<ForumComment>> getReplies(@PathVariable Long parentId) {
        List<ForumComment> replies = forumCommentService.getReplies(parentId);
        return Result.success(replies);
    }

    @ApiOperation("删除评论")
    @DeleteMapping("/delete/{id}")
    public Result<Void> deleteComment(@PathVariable Long id) {
        forumCommentService.deleteComment(id);
        return Result.success("删除成功", null);
    }

    @ApiOperation("点赞/取消点赞评论")
    @PostMapping("/like/{id}")
    public Result<Void> likeComment(
            @PathVariable Long id,
            @RequestParam(defaultValue = "true") boolean like) {
        forumCommentService.likeComment(id, like);
        return Result.success(like ? "点赞成功" : "取消点赞成功", null);
    }
}
