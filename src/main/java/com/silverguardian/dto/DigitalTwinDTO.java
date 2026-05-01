package com.silverguardian.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Data
public class DigitalTwinDTO {

    @Data
    public static class FamilyConnectionDTO {
        private Long id;
        private Long guardianUserId;
        private Long elderUserId;
        private String elderName;
        private String elderAvatar;
        private String relationType;
        private String relationName;
        private String connectionStatus;
        private LocalDateTime connectedAt;
        private Boolean canViewEmotionData;
        private Boolean canReceiveAlerts;
        private Boolean isPrimaryGuardian;
        private LocalDateTime lastViewedAt;
        private Integer viewCount;
    }

    @Data
    public static class ElderSummaryDTO {
        private Long elderUserId;
        private String name;
        private String avatar;
        private LocalDate lastUpdate;
        private String overallStatus;
        private BigDecimal overallRiskScore;
        private String riskLevel;
        private Integer unreadInsights;
        private Integer alertsLast7Days;
        private String dominantEmotion;
        private String trendDirection;
        private String lastCommunication;
    }

    @Data
    public static class EmotionalSnapshotDTO {
        private Long elderUserId;
        private LocalDate snapshotDate;
        private Integer daysOfData;
        private EmotionScore emotionScores;
        private String dominantEmotion;
        private String emotionalPattern;
        private String emotionalStability;
        private String peakEmotionTime;
        private String lowEmotionTime;
        private List<String> keyIndicators;
        private String recommendedApproach;
    }

    @Data
    public static class EmotionScore {
        private BigDecimal depression;
        private BigDecimal anxiety;
        private BigDecimal sadness;
        private BigDecimal anger;
        private BigDecimal happiness;
        private BigDecimal neutral;
    }

    @Data
    public static class EmotionTrendViewDTO {
        private Long elderUserId;
        private LocalDate startDate;
        private LocalDate endDate;
        private List<LocalDate> dates;
        private List<Double> depressionScores;
        private List<Double> anxietyScores;
        private List<Double> sadnessScores;
        private List<Double> happinessScores;
        private List<Double> stabilityScores;
        private String overallTrend;
        private BigDecimal avgDepression;
        private BigDecimal avgAnxiety;
        private BigDecimal avgHappiness;
    }

    @Data
    public static class EmotionSimulationRequest {
        private Long elderUserId;
        private String scenarioType;
        private String scenarioDescription;
        private String inputEvent;
        private String inputEventDetails;
        private String context;
    }

    @Data
    public static class EmotionSimulationResult {
        private Long simulationId;
        private Long elderUserId;
        private String scenarioType;
        private String scenarioName;
        private String inputEvent;
        private String simulatedPrimaryEmotion;
        private EmotionScore simulatedEmotionScores;
        private String reactionType;
        private String reactionName;
        private String expectedBehavior;
        private List<String> possibleResponses;
        private List<String> keyConcerns;
        private String recommendedApproach;
        private List<String> thingsToAvoid;
        private String empathyStatement;
        private String explanation;
        private BigDecimal confidence;
        private LocalDateTime createdAt;
    }

    @Data
    public static class InsightDTO {
        private Long id;
        private Long elderUserId;
        private LocalDate insightDate;
        private String insightType;
        private String insightTypeName;
        private String title;
        private String summary;
        private String detailedInsight;
        private String evidence;
        private String recommendation;
        private List<String> actionItems;
        private String urgency;
        private String urgencyName;
        private String category;
        private Boolean isRead;
        private Boolean isDismissed;
        private String trendDirection;
        private String trendDirectionName;
        private String comparisonToPrevious;
        private Integer priority;
        private LocalDateTime createdAt;
    }

    @Data
    public static class GuardianDashboardDTO {
        private Long guardianUserId;
        private List<ElderSummaryDTO> elders;
        private Integer totalElders;
        private Integer totalUnreadInsights;
        private Integer totalAlertsLast7Days;
        private List<InsightDTO> recentInsights;
        private String overallFamilyStatus;
    }

    @Data
    public static class ConnectionRequestDTO {
        private Long guardianUserId;
        private String elderPhone;
        private String elderName;
        private String relationType;
        private String relationName;
        private Boolean canViewEmotionData;
        private Boolean canReceiveAlerts;
        private String note;
    }

    @Data
    public static class ConnectionConfirmDTO {
        private String confirmationCode;
        private Boolean accept;
        private Boolean canViewEmotionData;
        private Boolean canReceiveAlerts;
    }

    @Data
    public static class RiskProfileForGuardianDTO {
        private Long elderUserId;
        private String elderName;
        private LocalDate profileDate;
        private Integer daysOfData;
        private BigDecimal overallRiskScore;
        private String riskLevel;
        private String riskLevelName;
        private EmotionScore avgEmotionScores;
        private Integer alertCountLast7Days;
        private List<String> keyIndicators;
        private List<String> riskFactors;
        private List<String> protectiveFactors;
        private String recommendedAction;
        private String followUpPriority;
        private String followUpPriorityName;
        private Boolean needsGuardianNotification;
    }
}
