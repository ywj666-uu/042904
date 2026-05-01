package com.yinfa.silverguardian.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;

@Data
public class DiaryDTO {

    private String title;

    @NotBlank(message = "日记内容不能为空")
    private String content;

    private Integer mood;

    private String voiceUrl;

    private Integer voiceDuration;

    private Integer isPublic;
}
