package com.silverguardian.dto;

import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class MemoryGraphDTO {

    private Long userId;
    private List<MemoryNodeDTO> nodes;
    private List<MemoryEdgeDTO> edges;
    private GraphStats stats;
    private Map<Integer, Long> decadeDistribution;
    private Map<String, Long> emotionDistribution;

    @Data
    public static class MemoryNodeDTO {
        private Long id;
        private String nodeType;
        private String content;
        private String summary;
        private Integer decade;
        private Integer yearStart;
        private Integer yearEnd;
        private String location;
        private String emotionTag;
        private Float emotionIntensity;
        private List<String> keywords;
        private List<String> relatedPeople;
        private Long parentNodeId;
        private Float confidence;
        private String source;
        private Map<String, Object> extra;
    }

    @Data
    public static class MemoryEdgeDTO {
        private Long id;
        private Long sourceNodeId;
        private Long targetNodeId;
        private String relationType;
        private String relationName;
        private Float weight;
        private String description;
    }

    @Data
    public static class GraphStats {
        private Integer totalNodes;
        private Integer totalEdges;
        private Integer uniqueDecades;
        private Integer uniqueEmotions;
        private Float avgConnectionsPerNode;
    }

    @Data
    public static class MemorySearchResult {
        private List<MemoryNodeDTO> nodes;
        private Integer totalCount;
    }
}
