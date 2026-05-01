package com.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("scent_suggestion")
public class ScentSuggestion {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long sessionId;

    private String scentName;

    private String description;

    private Float intensity;

    private String source;

    private String region;

    private String era;

    private String season;

    private String landmark;

    private Boolean isActivated;

    private LocalDateTime activatedAt;

    private String deviceId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Boolean isDeleted;
}
