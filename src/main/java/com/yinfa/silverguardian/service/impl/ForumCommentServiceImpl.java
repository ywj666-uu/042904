package com.yinfa.silverguardian.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yinfa.silverguardian.dto.ForumCommentDTO;
import com.yinfa.silverguardian.entity.ForumComment;
import com.yinfa.silverguardian.entity.ForumPost;
import com.yinfa.silverguardian.entity.User;
import com.yinfa.silverguardian.exception.BusinessException;
import com.yinfa.silverguardian.mapper.ForumCommentMapper;
import com.yinfa.silverguardian.mapper.ForumPostMapper;
import com.yinfa.silverguardian.mapper.UserMapper;
import com.yinfa.silverguardian.service.ForumCommentService;
import com.yinfa.silverguardian.util.UserContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
public class ForumCommentServiceImpl extends ServiceImpl<ForumCommentMapper, ForumComment> implements ForumCommentService {

    @Resource
    private UserMapper userMapper;

    @Resource
    private ForumPostMapper forumPostMapper;

    @Autowired(required = false)
    private com.yinfa.silverguardian.service.EmotionAnalysisService emotionAnalysisService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ForumComment addComment(ForumCommentDTO dto) {
        Long userId = UserContext.getUserId();

        // 验证帖子是否存在
        ForumPost post = forumPostMapper.selectById(dto.getPostId());
        if (post == null || post.getStatus() == 0) {
            throw new BusinessException("帖子不存在或已删除");
        }

        ForumComment comment = new ForumComment();
        comment.setPostId(dto.getPostId());
        comment.setUserId(userId);
        comment.setParentId(dto.getParentId() != null ? dto.getParentId() : 0L);
        comment.setReplyUserId(dto.getReplyUserId());
        comment.setContent(dto.getContent());
        comment.setLikeCount(0);
        comment.setStatus(1);

        this.save(comment);

        // 更新帖子评论数
        LambdaUpdateWrapper<ForumPost> postWrapper = new LambdaUpdateWrapper<>();
        postWrapper.eq(ForumPost::getId, dto.getPostId())
                .setSql("comment_count = comment_count + 1");
        forumPostMapper.update(null, postWrapper);

        log.info("用户发表评论: userId={}, postId={}, commentId={}", userId, dto.getPostId(), comment.getId());

        // 异步执行情感分析
        asyncAnalyzeEmotion(comment);

        // 填充用户信息后返回
        fillUserInfo(comment);
        return comment;
    }

    @Override
    public Page<ForumComment> getCommentsByPost(Long postId, Integer pageNum, Integer pageSize) {
        Page<ForumComment> page = new Page<>(pageNum, pageSize);
        
        // 只查询一级评论（parent_id = 0）
        LambdaQueryWrapper<ForumComment> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ForumComment::getPostId, postId)
                .eq(ForumComment::getParentId, 0)
                .eq(ForumComment::getStatus, 1)
                .orderByAsc(ForumComment::getCreateTime);
        
        Page<ForumComment> result = this.page(page, wrapper);
        fillUserInfo(result.getRecords());
        return result;
    }

    @Override
    public List<ForumComment> getReplies(Long parentId) {
        LambdaQueryWrapper<ForumComment> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ForumComment::getParentId, parentId)
                .eq(ForumComment::getStatus, 1)
                .orderByAsc(ForumComment::getCreateTime);
        
        List<ForumComment> replies = this.list(wrapper);
        fillUserInfo(replies);
        return replies;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteComment(Long id) {
        Long userId = UserContext.getUserId();
        Integer role = UserContext.getRole();
        
        ForumComment comment = this.getById(id);
        if (comment == null) {
            throw new BusinessException("评论不存在");
        }

        // 管理员可以删除任何评论，普通用户只能删除自己的
        if (role == null || role != 0) {
            if (!comment.getUserId().equals(userId)) {
                throw new BusinessException("无权操作此评论");
            }
        }

        this.removeById(id);

        // 更新帖子评论数
        LambdaUpdateWrapper<ForumPost> postWrapper = new LambdaUpdateWrapper<>();
        postWrapper.eq(ForumPost::getId, comment.getPostId())
                .setSql("comment_count = GREATEST(comment_count - 1, 0)");
        forumPostMapper.update(null, postWrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void likeComment(Long id, boolean like) {
        LambdaUpdateWrapper<ForumComment> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(ForumComment::getId, id);
        
        if (like) {
            wrapper.setSql("like_count = like_count + 1");
        } else {
            wrapper.setSql("like_count = GREATEST(like_count - 1, 0)");
        }
        
        this.update(wrapper);
    }

    private void fillUserInfo(ForumComment comment) {
        if (comment == null) return;
        User user = userMapper.selectById(comment.getUserId());
        if (user != null) {
            comment.setAuthorNickname(user.getNickname());
            comment.setAuthorAvatar(user.getAvatar());
        }
        
        if (comment.getReplyUserId() != null) {
            User replyUser = userMapper.selectById(comment.getReplyUserId());
            if (replyUser != null) {
                comment.setReplyUserName(replyUser.getNickname());
            }
        }
    }

    private void fillUserInfo(List<ForumComment> comments) {
        if (comments == null || comments.isEmpty()) return;
        
        Set<Long> userIds = new HashSet<>();
        for (ForumComment comment : comments) {
            userIds.add(comment.getUserId());
            if (comment.getReplyUserId() != null) {
                userIds.add(comment.getReplyUserId());
            }
        }
        
        if (userIds.isEmpty()) return;
        
        List<User> users = userMapper.selectBatchIds(new java.util.ArrayList<>(userIds));
        java.util.Map<Long, User> userMap = users.stream()
                .collect(Collectors.toMap(User::getId, u -> u));
        
        for (ForumComment comment : comments) {
            User user = userMap.get(comment.getUserId());
            if (user != null) {
                comment.setAuthorNickname(user.getNickname());
                comment.setAuthorAvatar(user.getAvatar());
            }
            
            if (comment.getReplyUserId() != null) {
                User replyUser = userMap.get(comment.getReplyUserId());
                if (replyUser != null) {
                    comment.setReplyUserName(replyUser.getNickname());
                }
            }
        }
    }

    @Async
    public void asyncAnalyzeEmotion(ForumComment comment) {
        if (emotionAnalysisService != null && StringUtils.hasText(comment.getContent())) {
            try {
                emotionAnalysisService.analyzeText(
                        comment.getUserId(),
                        comment.getContent(),
                        3,  // sourceType = 论坛评论
                        comment.getId()
                );
            } catch (Exception e) {
                log.error("评论情感分析异常: commentId={}", comment.getId(), e);
            }
        }
    }
}
