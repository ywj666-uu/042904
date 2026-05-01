package com.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

@Data
@TableName("depression_risk_profile")
public class DepressionRiskProfile {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private LocalDate profileDate;

    private BigDecimal overallRiskScore;

    private String riskLevel;

    private String riskCategory;

    private Integer daysMonitored;

    private BigDecimal depressionTrend;

    private BigDecimal anxietyTrend;

    private BigDecimal sadnessTrend;

    private BigDecimal emotionalVariability;

    private Integer voiceRecordings;

    private BigDecimal avgDepressionFromVoice;

    private BigDecimal avgAnxietyFromVoice;

    private Integer textEntries;

    private BigDecimal avgDepressionFromText;

    private BigDecimal avgAnxietyFromText;

    private String keyIndicators;

    private Integer alertCountLast7Days;

    private String severeIndicators;

    private String protectiveFactors;

    private String riskFactors;

    private String recommendedAction;

    private String followUpPriority;

    private String notificationMessage;

    private Boolean guardianNotified;

    private LocalDateTime guardianNotifiedAt;

    private String extraData;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Boolean isDeleted;

    @TableField(exist = false)
    private Map<String, Object> extra;

    public enum RiskLevel {
        VERY_LOW("very_low", "非常低"),
        LOW("low", "低"),
        MODERATE("moderate", "中等"),
        HIGH("high", "高"),
        VERY_HIGH("very_high", "非常高");

        private final String code;
        private final String name;

        RiskLevel(String code, String name) {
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

    public enum RiskCategory {
        EMOTIONAL("emotional", "情绪风险"),
        BEHAVIORAL("behavioral", "行为风险"),
        SOCIAL("social", "社交风险"),
        COGNITIVE("cognitive", "认知风险"),
        COMBINED("combined", "综合风险");

        private final String code;
        private final String name;

        RiskCategory(String code, String name) {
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

    public enum FollowUpPriority {
        IMMEDIATE("immediate", "立即跟进"),
        HIGH("high", "高优先级"),
        MEDIUM("medium", "中等优先级"),
        LOW("low", "低优先级"),
        ROUTINE("routine", "常规检查");

        private final String code;
        private final String name;

        FollowUpPriority(String code, String name) {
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
