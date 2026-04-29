package com.yinfa.silverguardian.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Map;

@Data
public class EmotionAnalysisResultDTO {

    private String emotionType;

    private BigDecimal depressionScore;

    private BigDecimal anxietyScore;

    private BigDecimal lonelinessScore;

    private BigDecimal happinessScore;

    private BigDecimal confidence;

    private Boolean needAlert;

    private String alertMessage;

    private Double processingTimeMs;

    private String modelUsed;

    private Boolean cacheHit;

    private String traceId;

    private FusionInfoDTO fusionInfo;

    private VoiceFeaturesDTO voiceFeatures;


    @Data
    public static class FusionInfoDTO {
        private String fusionMethod;
        private Double textWeight;
        private Double voiceWeight;
        private Map<String, Double> textContribution;
        private Map<String, Double> voiceContribution;
    }


    @Data
    public static class VoiceFeaturesDTO {
        private Double pitchMean;
        private Double pitchStd;
        private Double intensityMean;
        private Double intensityStd;
        private Double speechRate;
        private Double durationSeconds;
        private Double silenceRatio;
        private Map<String, Double> emotionHints;
    }
}
