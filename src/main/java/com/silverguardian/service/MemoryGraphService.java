package com.silverguardian.service;

import com.silverguardian.dto.MemoryGraphDTO;
import com.silverguardian.dto.NostalgiaPromptDTO;
import com.silverguardian.entity.MemoryNode;
import com.silverguardian.entity.MemoryEdge;

import java.util.List;
import java.util.Map;

public interface MemoryGraphService {

    MemoryGraphDTO getMemoryGraph(Long userId);

    MemoryGraphDTO getMemoryGraphByDecade(Long userId, Integer decade);

    MemoryNode addMemoryNode(Long userId, MemoryGraphDTO.MemoryNodeDTO nodeDTO);

    MemoryNode updateMemoryNode(Long nodeId, MemoryGraphDTO.MemoryNodeDTO nodeDTO);

    void deleteMemoryNode(Long nodeId);

    MemoryEdge addMemoryEdge(Long userId, MemoryGraphDTO.MemoryEdgeDTO edgeDTO);

    void deleteMemoryEdge(Long edgeId);

    List<MemoryNode> findRelatedMemories(Long nodeId);

    List<MemoryNode> searchMemories(Long userId, String keyword);

    Map<Integer, Long> getDecadeDistribution(Long userId);

    Map<String, Long> getEmotionDistribution(Long userId);

    Integer getTotalNodes(Long userId);

    Integer getTotalEdges(Long userId);

    NostalgiaPromptDTO generateNextPrompt(Long userId, String currentContext, String userResponse);

    NostalgiaPromptDTO generatePromptByDecade(Long userId, Integer decade);

    NostalgiaPromptDTO generatePromptByTopic(Long userId, String topic);

    String generateSessionSummary(Long userId, Long sessionId);

    void initEraContextData();

    List<Map<String, Object>> getEraContext(Integer decade, String category);

    void recordMemoryFromInteraction(Long userId, String content, String emotionTag, Integer decade);
}
