package com.yinfa.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("emotion_analysis")
public class EmotionAnalysis {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Integer sourceType;

    private Long sourceId;

    private Integer contentType;

    private String emotionType;

    private BigDecimal depressionScore;

    private BigDecimal anxietyScore;

    private BigDecimal lonelinessScore;

    private BigDecimal happinessScore;

    private String rawResponse;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
