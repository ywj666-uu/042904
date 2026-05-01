package com.silverguardian.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Data
public class FiveSensesDTO {

    @Data
    public static class ScentSuggestionDTO {
        private String name;
        private String description;
        private Float intensity;
        private String source;
        private String region;
    }

    @Data
    public static class MusicSuggestionDTO {
        private String name;
        private String artist;
        private Integer year;
        private String mood;
        private String description;
        private List<String> style;
    }

    @Data
    public static class LandmarkInfoDTO {
        private String name;
        private String nameEn;
        private String category;
        private Integer eraStart;
        private Integer eraEnd;
        private List<String> keywords;
        private String region;
        private String description;
        private List<String> scents;
        private List<String> associatedSounds;
    }

    @Data
    public static class PhotoAnalysisRequest {
        private Long userId;
        private String region;
        private String imageUrl;
    }

    @Data
    public static class PhotoAnalysisResponse {
        private Boolean success;
        private Map<String, Object> landmark;
        private String scene;
        private String season;
        private String clothingEra;
        private List<String> detectedKeywords;
        private BigDecimal confidence;
        private List<ScentSuggestionDTO> scentSuggestions;
        private List<MusicSuggestionDTO> musicSuggestions;
        private Map<String, Object> eraContext;
        private String errorMessage;
        private BigDecimal processingTimeMs;
        private String traceId;
    }

    @Data
    public static class FiveSensesRequest {
        private String era;
        private String region;
        private String season;
        private String landmark;
        private Long userId;
        private Boolean includeKnowledge;
    }

    @Data
    public static class FiveSensesResponse {
        private Boolean success;
        private String era;
        private String region;
        private String season;
        private Map<String, Object> landmark;
        private List<ScentSuggestionDTO> scentSuggestions;
        private List<MusicSuggestionDTO> musicSuggestions;
        private Map<String, Object> scentKnowledge;
        private Map<String, Object> musicKnowledge;
        private String nostalgicPrompt;
        private BigDecimal processingTimeMs;
        private String traceId;
    }

    @Data
    public static class NostalgicPromptRequest {
        private String era;
        private String region;
        private String season;
        private String scent;
        private String music;
        private String userEmotion;
    }

    @Data
    public static class NostalgicPromptResponse {
        private Boolean success;
        private String prompt;
        private ContextInfo context;
        private String traceId;
    }

    @Data
    public static class ContextInfo {
        private String era;
        private String region;
        private String season;
        private String scent;
        private String music;
        private String userEmotion;
    }

    @Data
    public static class LandmarkListResponse {
        private Boolean success;
        private String region;
        private List<LandmarkInfoDTO> landmarks;
        private Integer totalCount;
        private String traceId;
    }

    @Data
    public static class ScentKnowledgeResponse {
        private Boolean success;
        private String era;
        private String season;
        private Map<String, Object> knowledge;
        private String traceId;
    }

    @Data
    public static class MusicKnowledgeResponse {
        private Boolean success;
        private String era;
        private Map<String, Object> knowledge;
        private String traceId;
    }

    @Data
    public static class ScentActivationRequest {
        private Long userId;
        private Long sessionId;
        private String scentName;
        private Float intensity;
        private String deviceId;
    }

    @Data
    public static class ScentActivationResponse {
        private Boolean success;
        private String message;
        private Long scentSuggestionId;
    }

    @Data
    public static class MusicPlayRequest {
        private Long userId;
        private Long sessionId;
        private String musicName;
        private String artist;
        private String playUrl;
    }

    @Data
    public static class MusicPlayResponse {
        private Boolean success;
        private String message;
        private Long musicSuggestionId;
    }

    @Data
    public static class FiveSensesSessionStartDTO {
        private Long userId;
        private Long nostalgiaSessionId;
        private String era;
        private String region;
        private String season;
        private String landmark;
    }

    @Data
    public static class FiveSensesSessionEndDTO {
        private Long sessionId;
        private Float engagementScore;
        private Float emotionalDepth;
        private String dominantEmotion;
        private String notes;
    }
}
