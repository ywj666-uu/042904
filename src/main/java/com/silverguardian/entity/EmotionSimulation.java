package com.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@Data
@TableName("emotion_simulation")
public class EmotionSimulation {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long elderUserId;

    private Long guardianUserId;

    private String scenarioType;

    private String scenarioDescription;

    private String context;

    private String inputEvent;

    private String inputEventDetails;

    private String simulatedPrimaryEmotion;

    private BigDecimal simulatedDepressionScore;

    private BigDecimal simulatedAnxietyScore;

    private BigDecimal simulatedSadnessScore;

    private BigDecimal simulatedAngerScore;

    private BigDecimal simulatedHappinessScore;

    private BigDecimal simulatedNeutralScore;

    private String reactionType;

    private String expectedBehavior;

    private String possibleResponses;

    private String keyConcerns;

    private String recommendedApproach;

    private String thingsToAvoid;

    private String empathyStatement;

    private String explanation;

    private BigDecimal confidence;

    private String modelUsed;

    private Boolean isFavorite;

    private String note;

    private String extraData;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Boolean isDeleted;

    @TableField(exist = false)
    private Map<String, Object> extra;

    public enum ScenarioType {
        FAMILY_GATHERING("family_gathering", "家庭聚会"),
        MEDICAL_VISIT("medical_visit", "就医场景"),
        TECHNOLOGY_ISSUE("technology_issue", "科技使用问题"),
        MEMORY_TRIGGER("memory_trigger", "记忆触发"),
        SOCIAL_INTERACTION("social_interaction", "社交互动"),
        DAILY_LIFE("daily_life", "日常生活"),
        FINANCIAL_MATTER("financial_matter", "财务问题"),
        HEALTH_DECLINE("health_decline", "健康衰退"),
        LOSS_OF_FRIEND("loss_of_friend", "亲友离世"),
        LONELINESS("loneliness", "孤独感"),
        HOLIDAY_SEASON("holiday_season", "节日期间"),
        BIRTHDAY("birthday", "生日"),
        OTHER("other", "其他场景");

        private final String code;
        private final String name;

        ScenarioType(String code, String name) {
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

    public enum ReactionType {
        WITHDRAWAL("withdrawal", "退缩/沉默"),
        AGITATION("agitation", "烦躁/易怒"),
        SADNESS("sadness", "悲伤/哭泣"),
        ANXIETY("anxiety", "焦虑/担忧"),
        CONFUSION("confusion", "困惑/迷茫"),
        RESISTANCE("resistance", "抵触/拒绝"),
        ACCEPTANCE("acceptance", "接受/平静"),
        OPTIMISM("optimism", "乐观/积极"),
        GRATITUDE("gratitude", "感恩/感动"),
        UNCERTAIN("uncertain", "不确定");

        private final String code;
        private final String name;

        ReactionType(String code, String name) {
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
