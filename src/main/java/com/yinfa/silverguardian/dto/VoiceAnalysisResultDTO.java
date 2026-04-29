package com.yinfa.silverguardian.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Data
public class VoiceAnalysisResultDTO {

    private String transcription;

    private String detectedDialect;

    private String detectedDialectName;

    private BigDecimal dialectConfidence;

    private List<DialectCandidate> dialectCandidates;

    private EmotionAnalysisResultDTO textSentiment;

    private VoiceFeatures voiceFeatures;

    private AcousticEmotion acousticEmotion;

    private BigDecimal processingTimeMs;

    private String asrModelUsed;

    private String errorMessage;

    @Data
    public static class DialectCandidate {
        private String dialectCode;
        private String dialectName;
        private BigDecimal confidence;
    }

    @Data
    public static class VoiceFeatures {
        private BigDecimal durationSeconds;
        private BigDecimal volumeDb;
        private BigDecimal avgPitchHz;
        private BigDecimal pitchVariation;
        private BigDecimal speechRate;
        private BigDecimal jitter;
        private BigDecimal shimmer;
        private Integer silentSegments;
        private Integer speechSegments;
    }

    @Data
    public static class AcousticEmotion {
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
}
