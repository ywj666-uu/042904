package com.yinfa.silverguardian.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yinfa.silverguardian.dto.ForumCommentDTO;
import com.yinfa.silverguardian.entity.ForumComment;

import java.util.List;

public interface ForumCommentService extends IService<ForumComment> {

    ForumComment addComment(ForumCommentDTO dto);

    Page<ForumComment> getCommentsByPost(Long postId, Integer pageNum, Integer pageSize);

    List<ForumComment> getReplies(Long parentId);

    void deleteComment(Long id);

    void likeComment(Long id, boolean like);
}
