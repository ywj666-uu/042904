package com.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

@Data
@TableName("emotion_trend")
public class EmotionTrend {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private LocalDate trendDate;

    private Integer recordCount;

    private BigDecimal avgDepressionScore;

    private BigDecimal avgAnxietyScore;

    private BigDecimal avgSadnessScore;

    private BigDecimal avgAngerScore;

    private BigDecimal avgHappinessScore;

    private BigDecimal avgNeutralScore;

    private String dominantEmotion;

    private BigDecimal dominantEmotionScore;

    private String emotionalStability;

    private BigDecimal stabilityScore;

    private Integer alertCount;

    private String alertSummary;

    private String trendIndicator;

    private String trendDescription;

    private String dominantIndicators;

    private Boolean needsFollowUp;

    private String followUpSuggestion;

    private String extraData;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Boolean isDeleted;

    @TableField(exist = false)
    private Map<String, Object> extra;

    public enum EmotionalStability {
        VERY_STABLE("very_stable", "非常稳定"),
        STABLE("stable", "稳定"),
        MODERATE("moderate", "中等"),
        UNSTABLE("unstable", "不稳定"),
        VERY_UNSTABLE("very_unstable", "非常不稳定");

        private final String code;
        private final String name;

        EmotionalStability(String code, String name) {
            this.code = code;
            this.name = name;
        }

        public String getCode() {
            return code;
        }

        public String getName() {
            return name;
        }
    }

    public enum TrendIndicator {
        IMPROVING("improving", "改善"),
        STABLE("stable", "稳定"),
        WORSENING("worsening", "恶化"),
        INSUFFICIENT_DATA("insufficient_data", "数据不足");

        private final String code;
        private final String name;

        TrendIndicator(String code, String name) {
            this.code = code;
            this.name = name;
        }

        public String getCode() {
            return code;
        }

        public String getName() {
            return name;
        }
    }
}
