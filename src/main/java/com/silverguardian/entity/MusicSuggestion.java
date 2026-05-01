package com.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("music_suggestion")
public class MusicSuggestion {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long sessionId;

    private String musicName;

    private String artist;

    private Integer year;

    private String mood;

    private String description;

    private String style;

    private String era;

    private String region;

    private Boolean isPlayed;

    private LocalDateTime playedAt;

    private String playUrl;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Boolean isDeleted;
}
