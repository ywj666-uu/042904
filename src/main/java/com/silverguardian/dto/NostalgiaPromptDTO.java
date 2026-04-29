package com.silverguardian.dto;

import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class NostalgiaPromptDTO {

    private Long sessionId;
    private String promptType;
    private String promptText;
    private Integer targetDecade;
    private String targetTopic;
    private List<String> relatedTopics;
    private String eraContext;
    private List<EraContextDTO> eraContexts;
    private Integer turnNumber;
    private List<String> suggestedFollowUps;
    private String emotionStrategy;
    private Map<String, Object> extra;

    @Data
    public static class EraContextDTO {
        private String category;
        private String title;
        private String content;
        private String summary;
        private List<String> keywords;
        private Integer yearStart;
        private Integer yearEnd;
        private Float importance;
    }

    @Data
    public static class NostalgiaSessionStartDTO {
        private Long userId;
        private String sessionType;
        private Integer targetDecade;
        private String focusTopic;
        private List<Long> seedNodeIds;
    }

    @Data
    public static class NostalgiaInteractionDTO {
        private Long sessionId;
        private String userInput;
        private String emotionFromUser;
        private List<String> keywordsExtracted;
    }

    @Data
    public static class NostalgiaSummaryDTO {
        private Long sessionId;
        private Integer durationSeconds;
        private Integer turnsCount;
        private Float engagementScore;
        private Float emotionalDepth;
        private List<String> memoryNodesCreated;
        private List<String> connectionsMade;
        private String emotionalJourney;
        private String summary;
        private String nextRecommendation;
    }
}
