package com.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

@Data
@TableName("insight_generation")
public class InsightGeneration {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long elderUserId;

    private Long guardianUserId;

    private LocalDate insightDate;

    private String insightType;

    private String title;

    private String summary;

    private String detailedInsight;

    private String evidence;

    private String evidenceData;

    private String recommendation;

    private String actionItems;

    private String urgency;

    private String category;

    private Boolean isRead;

    private LocalDateTime readAt;

    private Boolean isDismissed;

    private LocalDateTime dismissedAt;

    private String parentInsightId;

    private String relatedInsightIds;

    private Integer priority;

    private String insightSource;

    private String trendDirection;

    private String comparisonToPrevious;

    private String extraData;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Boolean isDeleted;

    @TableField(exist = false)
    private Map<String, Object> extra;

    public enum InsightType {
        EMOTION_TREND("emotion_trend", "情绪趋势"),
        BEHAVIOR_PATTERN("behavior_pattern", "行为模式"),
        TRIGGER_IDENTIFICATION("trigger_identification", "触发因素"),
        COPING_MECHANISM("coping_mechanism", "应对机制"),
        COMMUNICATION_INSIGHT("communication_insight", "沟通洞察"),
        RISK_INDICATOR("risk_indicator", "风险指标"),
        POSITIVE_SIGNAL("positive_signal", "积极信号"),
        SOCIAL_PATTERN("social_pattern", "社交模式"),
        SLEEP_PATTERN("sleep_pattern", "睡眠模式"),
        ACTIVITY_PATTERN("activity_pattern", "活动模式"),
        MEMORY_PATTERN("memory_pattern", "记忆模式"),
        OTHER("other", "其他洞察");

        private final String code;
        private final String name;

        InsightType(String code, String name) {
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

    public enum Urgency {
        CRITICAL("critical", "紧急"),
        HIGH("high", "高"),
        MEDIUM("medium", "中等"),
        LOW("low", "低"),
        INFORMATIONAL("informational", "信息性");

        private final String code;
        private final String name;

        Urgency(String code, String name) {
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

    public enum TrendDirection {
        IMPROVING("improving", "改善"),
        STABLE("stable", "稳定"),
        WORSENING("worsening", "恶化"),
        FLUCTUATING("fluctuating", "波动"),
        UNCLEAR("unclear", "不明确");

        private final String code;
        private final String name;

        TrendDirection(String code, String name) {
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
