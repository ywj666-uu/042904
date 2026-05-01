package com.yinfa.silverguardian.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

@Data
public class ForumPostDTO {

    @NotBlank(message = "帖子标题不能为空")
    @Size(max = 200, message = "标题不能超过200字")
    private String title;

    @NotBlank(message = "帖子内容不能为空")
    private String content;

    private String category;
}
