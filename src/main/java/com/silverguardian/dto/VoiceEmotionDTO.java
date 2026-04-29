package com.silverguardian.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Data
public class VoiceEmotionDTO {

    private Long id;
    private Long userId;
    private String sourceType;
    private String sourceId;
    private BigDecimal durationSeconds;

    private AcousticFeatures acousticFeatures;
    private EmotionAnalysis emotionAnalysis;
    private AlertInfo alertInfo;

    private String transcription;
    private String detectedDialect;
    private LocalDateTime createdAt;

    @Data
    public static class AcousticFeatures {
        private BigDecimal avgPitchHz;
        private BigDecimal pitchVariation;
        private BigDecimal pitchRange;
        private BigDecimal volumeDb;
        private BigDecimal speechRate;
        private BigDecimal jitter;
        private BigDecimal shimmer;
        private BigDecimal pauseRatio;
        private BigDecimal energyVariation;
        private Integer silentSegments;
        private Integer speechSegments;
    }

    @Data
    public static class EmotionAnalysis {
        private String primaryEmotion;
        private BigDecimal depressionScore;
        private BigDecimal anxietyScore;
        private BigDecimal sadnessScore;
        private BigDecimal angerScore;
        private BigDecimal happinessScore;
        private BigDecimal neutralScore;
        private BigDecimal confidence;
        private List<String> indicators;
    }

    @Data
    public static class AlertInfo {
        private Boolean needAlert;
        private String alertLevel;
        private String alertMessage;
        private Boolean alertSent;
        private LocalDateTime alertSentAt;
    }

    @Data
    public static class VoiceAnalysisRequest {
        private Long userId;
        private String sourceType;
        private String sourceId;
        private String voiceUrl;
        private String voiceData;
        private String userDialect;
    }

    @Data
    public static class BatchAnalysisResult {
        private Integer totalProcessed;
        private Integer alertsFound;
        private List<VoiceEmotionDTO> results;
    }
}
