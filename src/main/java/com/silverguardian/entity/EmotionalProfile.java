package com.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

@Data
@TableName("emotional_profile")
public class EmotionalProfile {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private LocalDate profileDate;

    private Integer daysOfData;

    private BigDecimal avgDepressionScore;

    private BigDecimal avgAnxietyScore;

    private BigDecimal avgSadnessScore;

    private BigDecimal avgAngerScore;

    private BigDecimal avgHappinessScore;

    private BigDecimal avgNeutralScore;

    private BigDecimal emotionalStability;

    private String dominantEmotion;

    private BigDecimal dominantEmotionRatio;

    private String emotionalPattern;

    private String peakEmotionTime;

    private String lowEmotionTime;

    private BigDecimal socialEngagementScore;

    private BigDecimal memoryEngagementScore;

    private BigDecimal voiceEngagementScore;

    private String keyEmotionalIndicators;

    private String triggers;

    private String copingMechanisms;

    private String emotionalJourney;

    private String riskFactors;

    private String protectiveFactors;

    private String personalityInsights;

    private String communicationStyle;

    private String preferredTopics;

    private String avoidedTopics;

    private String recommendedApproach;

    private String notes;

    private String extraData;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Boolean isDeleted;

    @TableField(exist = false)
    private Map<String, Object> extra;

    public enum EmotionalPattern {
        STABLE("stable", "情绪稳定"),
        MODERATE_VARIATION("moderate_variation", "适度波动"),
        HIGH_VARIATION("high_variation", "波动较大"),
        CHRONIC_NEGATIVE("chronic_negative", "长期消极"),
        CHRONIC_POSITIVE("chronic_positive", "长期积极"),
        SITUATIONAL("situational", "情境反应型"),
        UNCLEAR("unclear", "模式不清晰");

        private final String code;
        private final String name;

        EmotionalPattern(String code, String name) {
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

    public enum CommunicationStyle {
        DIRECT("direct", "直接表达"),
        INDIRECT("indirect", "间接表达"),
        RESERVED("reserved", "内向保守"),
        EXPRESSIVE("expressive", "情感外露"),
        HUMOROUS("humorous", "幽默风趣"),
        SERIOUS("serious", "严肃认真"),
        NARRATIVE("narrative", "善于讲述"),
        QUESTIONING("questioning", "善于提问");

        private final String code;
        private final String name;

        CommunicationStyle(String code, String name) {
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
