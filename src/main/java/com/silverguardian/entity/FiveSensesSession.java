package com.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("five_senses_session")
public class FiveSensesSession {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long nostalgiaSessionId;

    private String era;

    private String region;

    private String season;

    private String landmark;

    private String status;

    private LocalDateTime startedAt;

    private LocalDateTime endedAt;

    private Integer durationSeconds;

    private Float engagementScore;

    private Float emotionalDepth;

    private String dominantEmotion;

    private String activeScent;

    private String activeMusic;

    private String scentDeviceId;

    private String notes;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Boolean isDeleted;
}
