package com.yinfa.silverguardian.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yinfa.silverguardian.dto.ForumPostDTO;
import com.yinfa.silverguardian.entity.ForumPost;
import com.yinfa.silverguardian.entity.User;
import com.yinfa.silverguardian.exception.BusinessException;
import com.yinfa.silverguardian.mapper.ForumPostMapper;
import com.yinfa.silverguardian.mapper.UserMapper;
import com.yinfa.silverguardian.service.ForumPostService;
import com.yinfa.silverguardian.util.UserContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
public class ForumPostServiceImpl extends ServiceImpl<ForumPostMapper, ForumPost> implements ForumPostService {

    @Resource
    private UserMapper userMapper;

    @Autowired(required = false)
    private com.yinfa.silverguardian.service.EmotionAnalysisService emotionAnalysisService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ForumPost publishPost(ForumPostDTO dto) {
        Long userId = UserContext.getUserId();

        ForumPost post = new ForumPost();
        post.setUserId(userId);
        post.setTitle(dto.getTitle());
        post.setContent(dto.getContent());
        post.setCategory(StringUtils.hasText(dto.getCategory()) ? dto.getCategory() : "生活分享");
        post.setViewCount(0);
        post.setLikeCount(0);
        post.setCommentCount(0);
        post.setIsTop(0);
        post.setStatus(1);

        this.save(post);

        log.info("用户发布帖子: userId={}, postId={}, title={}", userId, post.getId(), post.getTitle());

        // 异步执行情感分析
        asyncAnalyzeEmotion(post);

        return post;
    }

    @Override
    public Page<ForumPost> getPostList(Integer pageNum, Integer pageSize, String category, String keyword) {
        Page<ForumPost> page = new Page<>(pageNum, pageSize);
        
        LambdaQueryWrapper<ForumPost> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ForumPost::getStatus, 1);
        
        if (StringUtils.hasText(category)) {
            wrapper.eq(ForumPost::getCategory, category);
        }
        
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w
                    .like(ForumPost::getTitle, keyword)
                    .or()
                    .like(ForumPost::getContent, keyword)
            );
        }
        
        wrapper.orderByDesc(ForumPost::getIsTop)
                .orderByDesc(ForumPost::getCreateTime);
        
        Page<ForumPost> result = this.page(page, wrapper);
        fillUserInfo(result.getRecords());
        return result;
    }

    @Override
    public ForumPost getPostDetail(Long id) {
        ForumPost post = this.getById(id);
        if (post == null || post.getStatus() == 0) {
            throw new BusinessException("帖子不存在或已删除");
        }
        
        fillUserInfo(post);
        return post;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePost(Long id, ForumPostDTO dto) {
        Long userId = UserContext.getUserId();
        ForumPost post = this.getById(id);

        if (post == null || !post.getUserId().equals(userId)) {
            throw new BusinessException("帖子不存在或无权操作");
        }

        if (StringUtils.hasText(dto.getTitle())) {
            post.setTitle(dto.getTitle());
        }
        if (StringUtils.hasText(dto.getContent())) {
            post.setContent(dto.getContent());
        }
        if (StringUtils.hasText(dto.getCategory())) {
            post.setCategory(dto.getCategory());
        }
        post.setUpdateTime(LocalDateTime.now());

        this.updateById(post);

        // 内容有变化时重新分析情感
        if (StringUtils.hasText(dto.getContent())) {
            asyncAnalyzeEmotion(post);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePost(Long id) {
        Long userId = UserContext.getUserId();
        ForumPost post = this.getById(id);

        if (post == null) {
            throw new BusinessException("帖子不存在");
        }

        // 管理员可以删除任何帖子，普通用户只能删除自己的
        Integer role = UserContext.getRole();
        if (role != null && role == 0) {
            // 管理员
        } else if (!post.getUserId().equals(userId)) {
            throw new BusinessException("无权操作此帖子");
        }

        this.removeById(id);
    }

    @Override
    public Page<ForumPost> getMyPosts(Integer pageNum, Integer pageSize) {
        Long userId = UserContext.getUserId();
        Page<ForumPost> page = new Page<>(pageNum, pageSize);
        
        LambdaQueryWrapper<ForumPost> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ForumPost::getUserId, userId)
                .orderByDesc(ForumPost::getCreateTime);
        
        Page<ForumPost> result = this.page(page, wrapper);
        fillUserInfo(result.getRecords());
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void incrementViewCount(Long id) {
        LambdaUpdateWrapper<ForumPost> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(ForumPost::getId, id)
                .setSql("view_count = view_count + 1");
        this.update(wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void likePost(Long id, boolean like) {
        LambdaUpdateWrapper<ForumPost> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(ForumPost::getId, id);
        
        if (like) {
            wrapper.setSql("like_count = like_count + 1");
        } else {
            wrapper.setSql("like_count = GREATEST(like_count - 1, 0)");
        }
        
        this.update(wrapper);
    }

    private void fillUserInfo(ForumPost post) {
        if (post == null) return;
        User user = userMapper.selectById(post.getUserId());
        if (user != null) {
            post.setAuthorNickname(user.getNickname());
            post.setAuthorAvatar(user.getAvatar());
        }
    }

    private void fillUserInfo(List<ForumPost> posts) {
        if (posts == null || posts.isEmpty()) return;
        
        List<Long> userIds = posts.stream()
                .map(ForumPost::getUserId)
                .distinct()
                .collect(Collectors.toList());
        
        if (userIds.isEmpty()) return;
        
        List<User> users = userMapper.selectBatchIds(userIds);
        java.util.Map<Long, User> userMap = users.stream()
                .collect(Collectors.toMap(User::getId, u -> u));
        
        for (ForumPost post : posts) {
            User user = userMap.get(post.getUserId());
            if (user != null) {
                post.setAuthorNickname(user.getNickname());
                post.setAuthorAvatar(user.getAvatar());
            }
        }
    }

    @Async
    public void asyncAnalyzeEmotion(ForumPost post) {
        if (emotionAnalysisService != null && StringUtils.hasText(post.getContent())) {
            try {
                emotionAnalysisService.analyzeText(
                        post.getUserId(),
                        post.getContent(),
                        2,  // sourceType = 论坛帖子
                        post.getId()
                );
            } catch (Exception e) {
                log.error("帖子情感分析异常: postId={}", post.getId(), e);
            }
        }
    }
}
