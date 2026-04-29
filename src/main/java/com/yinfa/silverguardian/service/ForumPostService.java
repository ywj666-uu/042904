package com.yinfa.silverguardian.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yinfa.silverguardian.dto.ForumPostDTO;
import com.yinfa.silverguardian.entity.ForumPost;

public interface ForumPostService extends IService<ForumPost> {

    ForumPost publishPost(ForumPostDTO dto);

    Page<ForumPost> getPostList(Integer pageNum, Integer pageSize, String category, String keyword);

    ForumPost getPostDetail(Long id);

    void updatePost(Long id, ForumPostDTO dto);

    void deletePost(Long id);

    Page<ForumPost> getMyPosts(Integer pageNum, Integer pageSize);

    void incrementViewCount(Long id);

    void likePost(Long id, boolean like);
}
