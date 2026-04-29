package com.silverguardian.service.impl;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.silverguardian.dto.MemoryGraphDTO;
import com.silverguardian.dto.NostalgiaPromptDTO;
import com.silverguardian.entity.EraContext;
import com.silverguardian.entity.MemoryEdge;
import com.silverguardian.entity.MemoryNode;
import com.silverguardian.entity.NostalgiaSession;
import com.silverguardian.mapper.EraContextMapper;
import com.silverguardian.mapper.MemoryEdgeMapper;
import com.silverguardian.mapper.MemoryNodeMapper;
import com.silverguardian.mapper.NostalgiaSessionMapper;
import com.silverguardian.service.MemoryGraphService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class MemoryGraphServiceImpl implements MemoryGraphService {

    private final MemoryNodeMapper memoryNodeMapper;
    private final MemoryEdgeMapper memoryEdgeMapper;
    private final EraContextMapper eraContextMapper;
    private final NostalgiaSessionMapper nostalgiaSessionMapper;

    private final Map<String, List<NostalgiaPromptDTO.EraContextDTO>> eraContextCache = new ConcurrentHashMap<>();

    private static final String[] DEFAULT_PROMPT_TEMPLATES = {
            "您还记得{decade}年代的{topic}吗？能和我聊聊那时的故事吗？",
            "说起{topic}，您印象最深的是什么？那时的生活是怎样的？",
            "您年轻时经历过{decade}年代，那个年代发生了什么让您难忘的事？",
            "和我聊聊您{decade}年代的{topic}吧，那些日子一定很有意义。",
            "您还记得{decade}年代的{topic}是什么样子的吗？现在想来有什么感受？"
    };

    private static final String[] EMOTION_STRATEGIES = {
            "warm", "gentle", "curious", "reflective", "celebratory"
    };

    private static final String[] FOLLOW_UP_TEMPLATES = {
            "那之后呢？发生了什么？",
            "当时您的感受是怎样的？",
            "还有其他相关的故事吗？",
            "这件事对您后来的生活有什么影响？",
            "和我再多讲讲当时的细节吧。"
    };

    @Override
    public MemoryGraphDTO getMemoryGraph(Long userId) {
        MemoryGraphDTO dto = new MemoryGraphDTO();
        dto.setUserId(userId);

        List<MemoryNode> nodes = memoryNodeMapper.findByUserId(userId);
        List<MemoryEdge> edges = memoryEdgeMapper.findByUserId(userId);

        dto.setNodes(convertToNodeDTOs(nodes));
        dto.setEdges(convertToEdgeDTOs(edges));

        MemoryGraphDTO.GraphStats stats = new MemoryGraphDTO.GraphStats();
        stats.setTotalNodes(nodes.size());
        stats.setTotalEdges(edges.size());
        stats.setUniqueDecades((int) nodes.stream().map(MemoryNode::getDecade).filter(Objects::nonNull).distinct().count());
        stats.setUniqueEmotions((int) nodes.stream().map(MemoryNode::getEmotionTag).filter(StringUtils::hasText).distinct().count());
        stats.setAvgConnectionsPerNode(nodes.isEmpty() ? 0f : (float) edges.size() / nodes.size());
        dto.setStats(stats);

        dto.setDecadeDistribution(getDecadeDistribution(userId));
        dto.setEmotionDistribution(getEmotionDistribution(userId));

        return dto;
    }

    @Override
    public MemoryGraphDTO getMemoryGraphByDecade(Long userId, Integer decade) {
        MemoryGraphDTO dto = new MemoryGraphDTO();
        dto.setUserId(userId);

        List<MemoryNode> nodes = memoryNodeMapper.findByUserIdAndDecade(userId, decade);
        Set<Long> nodeIds = nodes.stream().map(MemoryNode::getId).collect(Collectors.toSet());

        List<MemoryEdge> edges = memoryEdgeMapper.findByUserId(userId).stream()
                .filter(e -> nodeIds.contains(e.getSourceNodeId()) || nodeIds.contains(e.getTargetNodeId()))
                .collect(Collectors.toList());

        dto.setNodes(convertToNodeDTOs(nodes));
        dto.setEdges(convertToEdgeDTOs(edges));

        return dto;
    }

    @Override
    @Transactional
    public MemoryNode addMemoryNode(Long userId, MemoryGraphDTO.MemoryNodeDTO nodeDTO) {
        MemoryNode node = new MemoryNode();
        node.setUserId(userId);
        node.setNodeType(nodeDTO.getNodeType() != null ? nodeDTO.getNodeType() : "memory");
        node.setContent(nodeDTO.getContent());
        node.setSummary(nodeDTO.getSummary() != null ? nodeDTO.getSummary() : extractSummary(nodeDTO.getContent()));
        node.setDecade(nodeDTO.getDecade());
        node.setYearStart(nodeDTO.getYearStart());
        node.setYearEnd(nodeDTO.getYearEnd());
        node.setLocation(nodeDTO.getLocation());
        node.setEmotionTag(nodeDTO.getEmotionTag());
        node.setEmotionIntensity(nodeDTO.getEmotionIntensity());
        node.setKeywords(nodeDTO.getKeywords() != null ? String.join(",", nodeDTO.getKeywords()) : null);
        node.setRelatedPeople(nodeDTO.getRelatedPeople() != null ? String.join(",", nodeDTO.getRelatedPeople()) : null);
        node.setParentNodeId(nodeDTO.getParentNodeId());
        node.setConfidence(nodeDTO.getConfidence() != null ? nodeDTO.getConfidence() : 1.0f);
        node.setSource(nodeDTO.getSource() != null ? nodeDTO.getSource() : "user_input");
        node.setExtraData(nodeDTO.getExtra() != null ? JSON.toJSONString(nodeDTO.getExtra()) : null);

        memoryNodeMapper.insert(node);
        log.info("已创建记忆节点: userId={}, nodeId={}", userId, node.getId());

        return node;
    }

    @Override
    @Transactional
    public MemoryNode updateMemoryNode(Long nodeId, MemoryGraphDTO.MemoryNodeDTO nodeDTO) {
        MemoryNode node = memoryNodeMapper.selectById(nodeId);
        if (node == null) {
            throw new RuntimeException("记忆节点不存在");
        }

        if (nodeDTO.getContent() != null) {
            node.setContent(nodeDTO.getContent());
        }
        if (nodeDTO.getSummary() != null) {
            node.setSummary(nodeDTO.getSummary());
        }
        if (nodeDTO.getDecade() != null) {
            node.setDecade(nodeDTO.getDecade());
        }
        if (nodeDTO.getYearStart() != null) {
            node.setYearStart(nodeDTO.getYearStart());
        }
        if (nodeDTO.getYearEnd() != null) {
            node.setYearEnd(nodeDTO.getYearEnd());
        }
        if (nodeDTO.getLocation() != null) {
            node.setLocation(nodeDTO.getLocation());
        }
        if (nodeDTO.getEmotionTag() != null) {
            node.setEmotionTag(nodeDTO.getEmotionTag());
        }
        if (nodeDTO.getEmotionIntensity() != null) {
            node.setEmotionIntensity(nodeDTO.getEmotionIntensity());
        }
        if (nodeDTO.getKeywords() != null) {
            node.setKeywords(String.join(",", nodeDTO.getKeywords()));
        }
        if (nodeDTO.getRelatedPeople() != null) {
            node.setRelatedPeople(String.join(",", nodeDTO.getRelatedPeople()));
        }
        if (nodeDTO.getConfidence() != null) {
            node.setConfidence(nodeDTO.getConfidence());
        }
        if (nodeDTO.getExtra() != null) {
            node.setExtraData(JSON.toJSONString(nodeDTO.getExtra()));
        }

        memoryNodeMapper.updateById(node);
        return node;
    }

    @Override
    @Transactional
    public void deleteMemoryNode(Long nodeId) {
        MemoryNode node = memoryNodeMapper.selectById(nodeId);
        if (node == null) {
            return;
        }

        memoryEdgeMapper.delete(
                new LambdaQueryWrapper<MemoryEdge>()
                        .eq(MemoryEdge::getSourceNodeId, nodeId)
                        .or()
                        .eq(MemoryEdge::getTargetNodeId, nodeId)
        );

        memoryNodeMapper.deleteById(nodeId);
    }

    @Override
    @Transactional
    public MemoryEdge addMemoryEdge(Long userId, MemoryGraphDTO.MemoryEdgeDTO edgeDTO) {
        MemoryEdge edge = new MemoryEdge();
        edge.setUserId(userId);
        edge.setSourceNodeId(edgeDTO.getSourceNodeId());
        edge.setTargetNodeId(edgeDTO.getTargetNodeId());
        edge.setRelationType(edgeDTO.getRelationType());
        edge.setRelationName(edgeDTO.getRelationName());
        edge.setWeight(edgeDTO.getWeight() != null ? edgeDTO.getWeight() : 1.0f);
        edge.setDescription(edgeDTO.getDescription());

        memoryEdgeMapper.insert(edge);
        log.info("已创建记忆边: userId={}, edgeId={}", userId, edge.getId());

        return edge;
    }

    @Override
    @Transactional
    public void deleteMemoryEdge(Long edgeId) {
        memoryEdgeMapper.deleteById(edgeId);
    }

    @Override
    public List<MemoryNode> findRelatedMemories(Long nodeId) {
        List<MemoryEdge> edges = memoryEdgeMapper.findConnectedToNode(nodeId);
        Set<Long> relatedNodeIds = new HashSet<>();

        for (MemoryEdge edge : edges) {
            if (edge.getSourceNodeId().equals(nodeId)) {
                relatedNodeIds.add(edge.getTargetNodeId());
            } else {
                relatedNodeIds.add(edge.getSourceNodeId());
            }
        }

        if (relatedNodeIds.isEmpty()) {
            return Collections.emptyList();
        }

        return relatedNodeIds.stream()
                .map(memoryNodeMapper::selectById)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    @Override
    public List<MemoryNode> searchMemories(Long userId, String keyword) {
        if (!StringUtils.hasText(keyword)) {
            return Collections.emptyList();
        }
        return memoryNodeMapper.searchByKeyword(userId, keyword.trim());
    }

    @Override
    public Map<Integer, Long> getDecadeDistribution(Long userId) {
        List<MemoryNode> nodes = memoryNodeMapper.findByUserId(userId);
        return nodes.stream()
                .filter(n -> n.getDecade() != null)
                .collect(Collectors.groupingBy(MemoryNode::getDecade, Collectors.counting()));
    }

    @Override
    public Map<String, Long> getEmotionDistribution(Long userId) {
        List<MemoryNode> nodes = memoryNodeMapper.findByUserId(userId);
        return nodes.stream()
                .filter(n -> StringUtils.hasText(n.getEmotionTag()))
                .collect(Collectors.groupingBy(MemoryNode::getEmotionTag, Collectors.counting()));
    }

    @Override
    public Integer getTotalNodes(Long userId) {
        return memoryNodeMapper.countByUserId(userId);
    }

    @Override
    public Integer getTotalEdges(Long userId) {
        return memoryEdgeMapper.countByUserId(userId);
    }

    @Override
    public NostalgiaPromptDTO generateNextPrompt(Long userId, String currentContext, String userResponse) {
        NostalgiaSession activeSession = nostalgiaSessionMapper.findActiveSession(userId).orElse(null);

        Integer targetDecade = activeSession != null ? activeSession.getTargetDecade() : null;
        String focusTopic = activeSession != null ? activeSession.getFocusTopic() : null;
        Integer turnNumber = activeSession != null ? activeSession.getTurnsCount() : 0;

        if (targetDecade == null) {
            targetDecade = inferMostRelevantDecade(userId);
        }

        List<NostalgiaPromptDTO.EraContextDTO> eraContexts = getRelevantEraContexts(targetDecade, focusTopic);

        String promptText = generatePromptText(userId, targetDecade, focusTopic, userResponse, currentContext);

        NostalgiaPromptDTO prompt = new NostalgiaPromptDTO();
        prompt.setSessionId(activeSession != null ? activeSession.getId() : null);
        prompt.setPromptType("guided");
        prompt.setPromptText(promptText);
        prompt.setTargetDecade(targetDecade);
        prompt.setTargetTopic(focusTopic);
        prompt.setRelatedTopics(getRelatedTopics(focusTopic, eraContexts));
        prompt.setEraContext(eraContexts.isEmpty() ? null : eraContexts.get(0).getContent());
        prompt.setEraContexts(eraContexts);
        prompt.setTurnNumber(turnNumber + 1);
        prompt.setSuggestedFollowUps(Arrays.asList(FOLLOW_UP_TEMPLATES));
        prompt.setEmotionStrategy(EMOTION_STRATEGIES[new Random().nextInt(EMOTION_STRATEGIES.length)]);

        return prompt;
    }

    @Override
    public NostalgiaPromptDTO generatePromptByDecade(Long userId, Integer decade) {
        List<NostalgiaPromptDTO.EraContextDTO> eraContexts = getRelevantEraContexts(decade, null);

        String topic = selectBestTopic(decade, eraContexts);
        String promptText = String.format(
                DEFAULT_PROMPT_TEMPLATES[new Random().nextInt(DEFAULT_PROMPT_TEMPLATES.length)],
                decade, topic
        );

        NostalgiaPromptDTO prompt = new NostalgiaPromptDTO();
        prompt.setPromptType("decade_based");
        prompt.setPromptText(promptText);
        prompt.setTargetDecade(decade);
        prompt.setTargetTopic(topic);
        prompt.setEraContexts(eraContexts);
        prompt.setRelatedTopics(getRelatedTopics(topic, eraContexts));
        prompt.setSuggestedFollowUps(Arrays.asList(FOLLOW_UP_TEMPLATES));

        return prompt;
    }

    @Override
    public NostalgiaPromptDTO generatePromptByTopic(Long userId, String topic) {
        Integer decade = inferDecadeForTopic(topic);
        List<NostalgiaPromptDTO.EraContextDTO> eraContexts = getRelevantEraContexts(decade, topic);

        String promptText = String.format(
                "和我聊聊您记忆中的%s吧。那是什么时候的事？",
                topic
        );

        NostalgiaPromptDTO prompt = new NostalgiaPromptDTO();
        prompt.setPromptType("topic_based");
        prompt.setPromptText(promptText);
        prompt.setTargetDecade(decade);
        prompt.setTargetTopic(topic);
        prompt.setEraContexts(eraContexts);
        prompt.setRelatedTopics(getRelatedTopics(topic, eraContexts));
        prompt.setSuggestedFollowUps(Arrays.asList(FOLLOW_UP_TEMPLATES));

        return prompt;
    }

    @Override
    public String generateSessionSummary(Long userId, Long sessionId) {
        NostalgiaSession session = nostalgiaSessionMapper.selectById(sessionId);
        if (session == null) {
            return "会话不存在";
        }

        StringBuilder summary = new StringBuilder();
        summary.append("怀旧疗法会话总结\n");
        summary.append("================\n\n");
        summary.append("会话类型: ").append(session.getSessionType() != null ? session.getSessionType() : "自动引导").append("\n");
        summary.append("目标年代: ").append(session.getTargetDecade() != null ? session.getTargetDecade() + "年代" : "全年代").append("\n");
        summary.append("主题: ").append(session.getFocusTopic() != null ? session.getFocusTopic() : "自由探索").append("\n\n");

        if (session.getDurationSeconds() != null) {
            summary.append("持续时长: ").append(formatDuration(session.getDurationSeconds())).append("\n");
        }
        if (session.getTurnsCount() != null) {
            summary.append("交互轮次: ").append(session.getTurnsCount()).append("\n");
        }
        if (session.getEngagementScore() != null) {
            summary.append("参与度评分: ").append(String.format("%.1f/5.0", session.getEngagementScore())).append("\n");
        }
        if (session.getEmotionalDepth() != null) {
            summary.append("情感深度: ").append(String.format("%.1f/5.0", session.getEmotionalDepth())).append("\n");
        }

        summary.append("\n发现的记忆: ").append(session.getMemoryNodesDiscovered() != null ? session.getMemoryNodesDiscovered() : "无").append("\n");
        summary.append("建立的关联: ").append(session.getEdgeConnections() != null ? session.getEdgeConnections() : "无").append("\n");

        if (session.getEmotionalJourney() != null) {
            summary.append("\n情感历程: ").append(session.getEmotionalJourney()).append("\n");
        }

        if (session.getSessionSummary() != null) {
            summary.append("\n详细总结: ").append(session.getSessionSummary()).append("\n");
        }

        if (session.getNextRecommendedTopic() != null) {
            summary.append("\n下次推荐主题: ").append(session.getNextRecommendedTopic()).append("\n");
        }

        return summary.toString();
    }

    @Override
    @Transactional
    public void initEraContextData() {
        log.info("开始初始化时代背景数据...");

        List<EraContext> existingContexts = eraContextMapper.selectList(
                new LambdaQueryWrapper<EraContext>().last("LIMIT 1")
        );

        if (!existingContexts.isEmpty()) {
            log.info("时代背景数据已存在，跳过初始化");
            return;
        }

        List<EraContext> contexts = buildDefaultEraContexts();

        for (EraContext context : contexts) {
            eraContextMapper.insert(context);
        }

        log.info("时代背景数据初始化完成，共添加 {} 条记录", contexts.size());
    }

    @Override
    public List<Map<String, Object>> getEraContext(Integer decade, String category) {
        List<EraContext> contexts;

        if (category != null) {
            contexts = eraContextMapper.findByDecadeAndCategory(decade, category);
        } else {
            contexts = eraContextMapper.findByDecade(decade);
        }

        return contexts.stream().map(this::convertToMap).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public void recordMemoryFromInteraction(Long userId, String content, String emotionTag, Integer decade) {
        if (!StringUtils.hasText(content)) {
            return;
        }

        MemoryGraphDTO.MemoryNodeDTO nodeDTO = new MemoryGraphDTO.MemoryNodeDTO();
        nodeDTO.setNodeType("memory");
        nodeDTO.setContent(content);
        nodeDTO.setSummary(extractSummary(content));
        nodeDTO.setDecade(decade);
        nodeDTO.setEmotionTag(emotionTag);
        nodeDTO.setSource("nostalgia_session");
        nodeDTO.setConfidence(0.8f);

        addMemoryNode(userId, nodeDTO);
    }

    private List<MemoryGraphDTO.MemoryNodeDTO> convertToNodeDTOs(List<MemoryNode> nodes) {
        return nodes.stream().map(this::convertToNodeDTO).collect(Collectors.toList());
    }

    private MemoryGraphDTO.MemoryNodeDTO convertToNodeDTO(MemoryNode node) {
        MemoryGraphDTO.MemoryNodeDTO dto = new MemoryGraphDTO.MemoryNodeDTO();
        dto.setId(node.getId());
        dto.setNodeType(node.getNodeType());
        dto.setContent(node.getContent());
        dto.setSummary(node.getSummary());
        dto.setDecade(node.getDecade());
        dto.setYearStart(node.getYearStart());
        dto.setYearEnd(node.getYearEnd());
        dto.setLocation(node.getLocation());
        dto.setEmotionTag(node.getEmotionTag());
        dto.setEmotionIntensity(node.getEmotionIntensity());
        dto.setKeywords(StringUtils.hasText(node.getKeywords()) ? Arrays.asList(node.getKeywords().split(",")) : null);
        dto.setRelatedPeople(StringUtils.hasText(node.getRelatedPeople()) ? Arrays.asList(node.getRelatedPeople().split(",")) : null);
        dto.setParentNodeId(node.getParentNodeId());
        dto.setConfidence(node.getConfidence());
        dto.setSource(node.getSource());

        if (StringUtils.hasText(node.getExtraData())) {
            try {
                dto.setExtra(JSON.parseObject(node.getExtraData()));
            } catch (Exception e) {
                log.warn("解析额外数据失败: {}", e.getMessage());
            }
        }

        return dto;
    }

    private List<MemoryGraphDTO.MemoryEdgeDTO> convertToEdgeDTOs(List<MemoryEdge> edges) {
        return edges.stream().map(this::convertToEdgeDTO).collect(Collectors.toList());
    }

    private MemoryGraphDTO.MemoryEdgeDTO convertToEdgeDTO(MemoryEdge edge) {
        MemoryGraphDTO.MemoryEdgeDTO dto = new MemoryGraphDTO.MemoryEdgeDTO();
        dto.setId(edge.getId());
        dto.setSourceNodeId(edge.getSourceNodeId());
        dto.setTargetNodeId(edge.getTargetNodeId());
        dto.setRelationType(edge.getRelationType());
        dto.setRelationName(edge.getRelationName());
        dto.setWeight(edge.getWeight());
        dto.setDescription(edge.getDescription());
        return dto;
    }

    private String extractSummary(String content) {
        if (!StringUtils.hasText(content)) {
            return null;
        }

        String cleaned = content.replaceAll("\\s+", " ").trim();
        if (cleaned.length() <= 100) {
            return cleaned;
        }

        return cleaned.substring(0, 97) + "...";
    }

    private Integer inferMostRelevantDecade(Long userId) {
        Map<Integer, Long> distribution = getDecadeDistribution(userId);

        if (!distribution.isEmpty()) {
            return distribution.entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .get().getKey();
        }

        return 1970;
    }

    private Integer inferDecadeForTopic(String topic) {
        Map<String, Integer> topicDecadeMap = new HashMap<>();
        topicDecadeMap.put("文革", 1960);
        topicDecadeMap.put("改革开放", 1980);
        topicDecadeMap.put("上山下乡", 1960);
        topicDecadeMap.put("粮票", 1960);
        topicDecadeMap.put("布票", 1960);
        topicDecadeMap.put("三大件", 1970);
        topicDecadeMap.put("黑白电视", 1980);
        topicDecadeMap.put("收录机", 1980);
        topicDecadeMap.put("自行车", 1970);
        topicDecadeMap.put("缝纫机", 1970);
        topicDecadeMap.put("手表", 1970);
        topicDecadeMap.put("生产队", 1960);
        topicDecadeMap.put("大锅饭", 1960);
        topicDecadeMap.put("包产到户", 1980);
        topicDecadeMap.put("下海", 1990);
        topicDecadeMap.put("万元户", 1980);

        if (topic != null) {
            String lowerTopic = topic.toLowerCase();
            for (Map.Entry<String, Integer> entry : topicDecadeMap.entrySet()) {
                if (lowerTopic.contains(entry.getKey())) {
                    return entry.getValue();
                }
            }
        }

        return 1980;
    }

    private String selectBestTopic(Integer decade, List<NostalgiaPromptDTO.EraContextDTO> eraContexts) {
        if (!CollectionUtils.isEmpty(eraContexts)) {
            return eraContexts.get(0).getTitle();
        }

        Map<Integer, String[]> defaultTopics = new HashMap<>();
        defaultTopics.put(1950, new String[]{"土地改革", "抗美援朝", "新中国成立"});
        defaultTopics.put(1960, new String[]{"文化大革命", "上山下乡", "三年困难时期"});
        defaultTopics.put(1970, new String[]{"改革开放", "恢复高考", "三大件"});
        defaultTopics.put(1980, new String[]{"万元户", "下海经商", "黑白电视"});
        defaultTopics.put(1990, new String[]{"市场经济", "下海", "彩电冰箱"});
        defaultTopics.put(2000, new String[]{"互联网", "手机普及", "住房改革"});

        String[] topics = defaultTopics.get(decade);
        if (topics != null && topics.length > 0) {
            return topics[new Random().nextInt(topics.length)];
        }

        return "生活";
    }

    private List<String> getRelatedTopics(String currentTopic, List<NostalgiaPromptDTO.EraContextDTO> eraContexts) {
        Set<String> topics = new LinkedHashSet<>();

        if (StringUtils.hasText(currentTopic)) {
            topics.add(currentTopic);
        }

        for (NostalgiaPromptDTO.EraContextDTO context : eraContexts) {
            if (context.getKeywords() != null) {
                topics.addAll(context.getKeywords().stream().limit(2).collect(Collectors.toList()));
            }
        }

        List<String> defaultTopics = Arrays.asList("家庭生活", "工作经历", "教育经历", "旅行回忆", "亲友故事");
        for (String topic : defaultTopics) {
            if (topics.size() < 5) {
                topics.add(topic);
            }
        }

        return new ArrayList<>(topics).subList(0, Math.min(topics.size(), 5));
    }

    private String generatePromptText(Long userId, Integer decade, String topic, String userResponse, String currentContext) {
        if (StringUtils.hasText(userResponse)) {
            return generateFollowUpPrompt(userResponse, currentContext);
        }

        String userRegion = getUserRegion(userId);
        List<EraContext> relevantContexts = getRelevantContextsForRegion(decade, userRegion);

        if (!CollectionUtils.isEmpty(relevantContexts)) {
            return generatePromptFromContexts(relevantContexts, decade);
        }

        return generateDefaultPrompt(decade, topic, userRegion);
    }

    private String getUserRegion(Long userId) {
        return "长春";
    }

    private List<EraContext> getRelevantContextsForRegion(Integer decade, String region) {
        if (decade == null) {
            decade = inferMostRelevantDecade(null);
        }

        List<EraContext> allContexts = eraContextMapper.findByDecade(decade);

        if (CollectionUtils.isEmpty(allContexts)) {
            return Collections.emptyList();
        }

        List<EraContext> regionContexts = allContexts.stream()
                .filter(c -> StringUtils.hasText(c.getRegion())
                        && (c.getRegion().contains(region)
                        || "东北".equals(c.getRegion())
                        || "全国".equals(c.getRegion())))
                .sorted(Comparator.comparing(EraContext::getImportance).reversed())
                .collect(Collectors.toList());

        if (CollectionUtils.isEmpty(regionContexts)) {
            return allContexts.stream()
                    .sorted(Comparator.comparing(EraContext::getImportance).reversed())
                    .limit(3)
                    .collect(Collectors.toList());
        }

        return regionContexts;
    }

    private String generatePromptFromContexts(List<EraContext> contexts, Integer decade) {
        if (CollectionUtils.isEmpty(contexts)) {
            return generateDefaultPrompt(decade, null, "长春");
        }

        EraContext context = contexts.get(0);
        String content = context.getContent();
        String title = context.getTitle();
        String keywords = context.getKeywords();

        List<String> sensoryKeywords = extractSensoryKeywords(keywords);

        if (sensoryKeywords.isEmpty() && StringUtils.hasText(keywords)) {
            sensoryKeywords = Arrays.asList(keywords.split(","));
        }

        List<String> sensoryTemplates = buildSensoryTemplates(context);

        if (!sensoryTemplates.isEmpty()) {
            return sensoryTemplates.get(new Random().nextInt(sensoryTemplates.size()));
        }

        List<String> warmTemplates = new ArrayList<>();
        warmTemplates.add(String.format(
                "您还记得%s吗？想起%s，脑海里会浮现出什么样的画面？那种感觉现在想来还清晰吗？",
                title, title));
        warmTemplates.add(String.format(
                "说起%s，您最先想到的是什么？是某个具体的东西，还是某个人，或是某种特别的味道？",
                title));
        warmTemplates.add(String.format(
                "%s——这个话题让您想起了什么？能和我聊聊那时的情景吗？",
                title));

        if (decade != null) {
            warmTemplates.add(String.format(
                    "在%s，%s是怎样的？能和我分享一些那时的记忆吗？",
                    decade + "年代", title));
        }

        return warmTemplates.get(new Random().nextInt(warmTemplates.size()));
    }

    private List<String> extractSensoryKeywords(String keywords) {
        List<String> sensory = new ArrayList<>();
        if (!StringUtils.hasText(keywords)) {
            return sensory;
        }

        String[] words = keywords.split(",");
        for (String word : words) {
            String trimmed = word.trim();
            if (isSensoryKeyword(trimmed)) {
                sensory.add(trimmed);
            }
        }

        return sensory;
    }

    private boolean isSensoryKeyword(String word) {
        String[] sensoryIndicators = {
                "味", "香", "臭", "甜", "酸", "苦", "辣", "咸",
                "暖", "热", "冷", "凉", "冰", "火", "炉", "炕",
                "软", "硬", "滑", "糙", "棉", "布", "皮", "毛",
                "响", "声", "音", "乐", "歌", "剧", "影",
                "色", "白", "黑", "红", "绿", "蓝", "黄",
                "烟", "灰", "煤", "炭", "油", "酒", "茶", "饭",
                "车", "房", "楼", "院", "街", "路", "店", "厂"
        };

        for (String indicator : sensoryIndicators) {
            if (word.contains(indicator)) {
                return true;
            }
        }

        return false;
    }

    private List<String> buildSensoryTemplates(EraContext context) {
        List<String> templates = new ArrayList<>();
        String title = context.getTitle();
        String keywords = context.getKeywords();
        String region = context.getRegion();
        Integer decade = context.getDecade();

        String decadeStr = decade != null ? decade + "年代" : "那个年代";
        String regionStr = StringUtils.hasText(region) ? region : "";

        if (StringUtils.hasText(keywords)) {
            String[] keywordArray = keywords.split(",");
            for (String kw : keywordArray) {
                String trimmed = kw.trim();
                if (isSensoryKeyword(trimmed)) {
                    if (trimmed.contains("味") || trimmed.contains("香") || trimmed.contains("甜") || trimmed.contains("酸")) {
                        templates.add(String.format(
                                "您还记得%s的味道吗？想起%s，嘴里是什么感觉？那种香气现在还能回想起来吗？",
                                trimmed, trimmed));
                    } else if (trimmed.contains("暖") || trimmed.contains("热") || trimmed.contains("冷") || trimmed.contains("冰") || trimmed.contains("炉") || trimmed.contains("炕")) {
                        templates.add(String.format(
                                "想起%s，身体是什么感觉？是那种暖乎乎的，还是冷冰冰的？那种温度感现在还能体会到吗？",
                                trimmed));
                    } else if (trimmed.contains("响") || trimmed.contains("声") || trimmed.contains("音") || trimmed.contains("乐") || trimmed.contains("歌")) {
                        templates.add(String.format(
                                "您还记得%s的声音吗？那是怎样的一种声音？现在耳边似乎还能响起吗？",
                                trimmed));
                    } else if (trimmed.contains("色") || trimmed.contains("白") || trimmed.contains("黑") || trimmed.contains("红") || trimmed.contains("绿")) {
                        templates.add(String.format(
                                "您还记得%s的颜色吗？那是怎样的一种色彩？闭上眼睛，那画面还能浮现出来吗？",
                                trimmed));
                    } else if (trimmed.contains("车") || trimmed.contains("房") || trimmed.contains("楼") || trimmed.contains("院") || trimmed.contains("街")) {
                        templates.add(String.format(
                                "您还记得%s吗？那时的%s是什么样子的？有什么特别的细节让您至今难忘？",
                                trimmed, trimmed));
                    }
                }
            }
        }

        if (!StringUtils.hasText(regionStr) || "长春".equals(regionStr) || "东北".equals(regionStr)) {
            templates.add(String.format(
                    "在%s的%s，您还记得%s吗？能和我聊聊那时的生活是什么样子的吗？",
                    decadeStr,
                    StringUtils.hasText(regionStr) ? regionStr : "",
                    title));
        }

        templates.add(String.format(
                "您还记得%s吗？每当想起%s，心里是什么感觉？是暖暖的，还是有些酸酸的？",
                title, title));

        templates.add(String.format(
                "说起%s，最先浮现在您脑海里的画面是什么？能和我描述一下吗？",
                title));

        templates.add(String.format(
                "%s——这个词让您想起了什么具体的东西或具体的场景？",
                title));

        templates.add(String.format(
                "在%s，您最常接触的是什么？那种熟悉的感觉现在还能回想起来吗？",
                decadeStr));

        templates.add(String.format(
                "您还记得第一次接触%s是什么时候吗？那时的心情是怎样的？",
                title));

        templates.add(String.format(
                "想起%s，您最先想到的是谁？那时都有哪些人在场？",
                title));

        return templates;
    }

    private String generateDefaultPrompt(Integer decade, String topic, String region) {
        String decadeStr = decade != null ? decade + "年代" : "过去";
        String regionStr = StringUtils.hasText(region) ? region : "";

        List<String> defaultSensoryPrompts = new ArrayList<>();

        if ("长春".equals(regionStr) || "东北".equals(regionStr)) {
            defaultSensoryPrompts.add(String.format(
                    "您还记得%s冬天里蜂窝煤炉的暖意吗？那种红红的炉火，温暖了多少个寒冷的夜晚？",
                    decadeStr));
            defaultSensoryPrompts.add(String.format(
                    "想起%s，您脑海里最先浮现的是什么？是一汽的大卡车，还是长影的老电影？",
                    decadeStr));
            defaultSensoryPrompts.add(String.format(
                    "您还记得%s家里那口酸菜缸吗？秋末腌酸菜，冬天吃酸菜白肉，那种酸香味至今难忘。",
                    decadeStr));
            defaultSensoryPrompts.add(String.format(
                    "在%s的平房大杂院里，邻居们相处得怎样？有什么温暖的故事值得回忆吗？",
                    decadeStr));
        }

        defaultSensoryPrompts.add(String.format(
                "您还记得%s家里的老物件吗？比如那块老手表、那辆永久牌自行车，它们背后有什么故事？",
                decadeStr));
        defaultSensoryPrompts.add(String.format(
                "想起%s，心里是什么感觉？是那种暖暖的怀旧，还是有些淡淡的伤感？",
                decadeStr));
        defaultSensoryPrompts.add(String.format(
                "在%s，您最常吃的是什么？那种味道现在还能回想起来吗？",
                decadeStr));
        defaultSensoryPrompts.add(String.format(
                "您还记得%s最让您开心的一件事是什么？能和我分享一下吗？",
                decadeStr));
        defaultSensoryPrompts.add(String.format(
                "在%s，有没有什么特别的声音让您至今难忘？比如广播声、吆喝声、或者某首歌？",
                decadeStr));
        defaultSensoryPrompts.add(String.format(
                "您还记得%s穿的衣服吗？的确良衬衫、军便服、绿军装，穿着是什么感觉？",
                decadeStr));

        if (StringUtils.hasText(topic)) {
            defaultSensoryPrompts.add(String.format(
                    "您还记得%s的%s吗？能和我聊聊那时的情景吗？",
                    decadeStr, topic));
        }

        return defaultSensoryPrompts.get(new Random().nextInt(defaultSensoryPrompts.size()));
    }

    private String generateFollowUpPrompt(String userResponse, String currentContext) {
        if (!StringUtils.hasText(userResponse)) {
            List<String> warmOpens = Arrays.asList(
                    "还有什么温暖的回忆想和我分享吗？",
                    "闭上眼睛，还有什么画面在脑海里浮现吗？",
                    "还有什么特别的感觉想和我说说吗？"
            );
            return warmOpens.get(new Random().nextInt(warmOpens.size()));
        }

        String lowerResponse = userResponse.toLowerCase();

        if (lowerResponse.contains("开心") || lowerResponse.contains("高兴") || lowerResponse.contains("快乐") || lowerResponse.contains("幸福")) {
            List<String> happyPrompts = Arrays.asList(
                    "听起来那是多么温暖的时刻啊！能再多描述一下当时的情景吗？比如周围的环境、在场的人、或是空气中的味道？",
                    "真好，那样的快乐一定很难忘！闭上眼睛想想，还有什么细节让当时的您那么开心？",
                    "能分享这样的快乐真好！那时的快乐和现在的快乐有什么不一样吗？"
            );
            return happyPrompts.get(new Random().nextInt(happyPrompts.size()));
        }

        if (lowerResponse.contains("难过") || lowerResponse.contains("伤心") || lowerResponse.contains("悲伤") || lowerResponse.contains("难受")) {
            List<String> sadPrompts = Arrays.asList(
                    "我理解，那种感觉一定不太好受。如果您愿意，可以再多说说。有时候说出来，心里会轻松一些。",
                    "那样的时刻一定很难熬。那时有谁陪伴在您身边吗？或者有什么东西能给您带来些许安慰？",
                    "想起那些难过的事，心里一定不是滋味。但正是这些经历，才让我们更加珍惜现在的时光，您说是吗？"
            );
            return sadPrompts.get(new Random().nextInt(sadPrompts.size()));
        }

        if (lowerResponse.contains("难忘") || lowerResponse.contains("印象深刻")) {
            List<String> memorablePrompts = Arrays.asList(
                    "是什么让这件事让您这么难忘？是某个具体的细节，还是某种特别的感受？",
                    "能给我多描述一下当时的画面吗？比如颜色、声音、味道，任何让您记忆犹新的细节。",
                    "从那以后，这件事对您有什么影响吗？比如改变了您对某些事的看法？"
            );
            return memorablePrompts.get(new Random().nextInt(memorablePrompts.size()));
        }

        if (lowerResponse.contains("那时") || lowerResponse.contains("当时")) {
            List<String> thenPrompts = Arrays.asList(
                    "那时的生活和现在有什么不一样的地方吗？比如吃的、穿的、用的，或是人与人之间的相处方式？",
                    "那时您最常做的事情是什么？那种忙碌或悠闲的感觉，现在还能体会到吗？",
                    "如果能回到那时，您最想做什么？或者最想和谁说说话？"
            );
            return thenPrompts.get(new Random().nextInt(thenPrompts.size()));
        }

        if (lowerResponse.contains("味道") || lowerResponse.contains("香") || lowerResponse.contains("吃")) {
            List<String> tastePrompts = Arrays.asList(
                    "那种味道现在还能回想起来吗？是咸的、甜的、还是酸的？有没有什么特别的调料或做法让它与众不同？",
                    "是谁做的这道菜？或者是在哪里吃的？那种场景和味道一起，构成了最难忘的记忆。",
                    "现在还能吃到那种味道吗？或者那种味道只存在于记忆里了？"
            );
            return tastePrompts.get(new Random().nextInt(tastePrompts.size()));
        }

        if (lowerResponse.contains("暖") || lowerResponse.contains("冷") || lowerResponse.contains("火") || lowerResponse.contains("炉")) {
            List<String> temperaturePrompts = Arrays.asList(
                    "那种温度感现在还能体会到吗？是那种从脚底暖到心里的感觉，还是冻得缩手缩脚的记忆？",
                    "那时是靠什么取暖或降温的？那些老物件（比如煤炉、蒲扇），它们有什么故事吗？",
                    "和现在的空调暖气相比，那时的取暖方式有什么不一样的感觉？"
            );
            return temperaturePrompts.get(new Random().nextInt(temperaturePrompts.size()));
        }

        if (lowerResponse.contains("声音") || lowerResponse.contains("响") || lowerResponse.contains("歌") || lowerResponse.contains("广播")) {
            List<String> soundPrompts = Arrays.asList(
                    "那是怎样的一种声音？现在闭上眼睛，耳边似乎还能响起吗？",
                    "第一次听到那声音是什么时候？在什么场景下？",
                    "那声音背后有什么故事吗？比如某首歌、某个广播节目，它们陪伴了您多少时光？"
            );
            return soundPrompts.get(new Random().nextInt(soundPrompts.size()));
        }

        List<String> gentleFollowUps = Arrays.asList(
                "真有意思！能再多给我讲讲当时的细节吗？比如周围的环境，或者您心里的感受？",
                "我在认真听呢。还有什么相关的故事想和我分享吗？",
                "这让我很好奇——当时您是怎么想的？或者有什么特别的反应？",
                "您说得真好。闭上眼睛再想想，还有什么画面或感觉浮现出来吗？",
                "感谢您和我分享这些记忆。如果还有什么想说的，我随时都在听。"
        );

        return gentleFollowUps.get(new Random().nextInt(gentleFollowUps.size()));
    }

    private List<NostalgiaPromptDTO.EraContextDTO> getRelevantEraContexts(Integer decade, String topic) {
        List<NostalgiaPromptDTO.EraContextDTO> result = new ArrayList<>();

        if (decade == null) {
            decade = 1980;
        }

        List<EraContext> contexts = eraContextMapper.findByDecade(decade);

        if (CollectionUtils.isEmpty(contexts)) {
            contexts = getDefaultEraContextsForDecade(decade);
        }

        for (EraContext context : contexts) {
            NostalgiaPromptDTO.EraContextDTO dto = new NostalgiaPromptDTO.EraContextDTO();
            dto.setCategory(context.getCategory());
            dto.setTitle(context.getTitle());
            dto.setContent(context.getContent());
            dto.setSummary(context.getSummary());
            dto.setYearStart(context.getYearStart());
            dto.setYearEnd(context.getYearEnd());
            dto.setImportance(context.getImportance());

            if (StringUtils.hasText(context.getKeywords())) {
                dto.setKeywords(Arrays.asList(context.getKeywords().split(",")));
            }

            result.add(dto);
        }

        return result;
    }

    private List<EraContext> getDefaultEraContextsForDecade(Integer decade) {
        List<EraContext> contexts = new ArrayList<>();

        if (decade == 1960) {
            contexts.add(createEraContext(1960, 1960, 1969, "social_change", "文化大革命", "1966年开始的文化大革命对中国社会产生了深远影响。"));
            contexts.add(createEraContext(1960, 1968, 1978, "social_change", "上山下乡运动", "知识青年上山下乡运动，数百万城市青年到农村接受贫下中农再教育。"));
            contexts.add(createEraContext(1960, 1959, 1961, "economy", "三年困难时期", "大跃进和人民公社化运动导致的经济困难时期。"));
        } else if (decade == 1970) {
            contexts.add(createEraContext(1970, 1978, 1978, "social_change", "改革开放", "1978年十一届三中全会开启了中国改革开放的新时期。"));
            contexts.add(createEraContext(1970, 1977, 1977, "education", "恢复高考", "1977年恢复高考制度，改变了无数人的命运。"));
            contexts.add(createEraContext(1970, 1970, 1979, "family_life", "三大件", "手表、自行车、缝纫机是当时结婚的'三大件'。"));
        } else if (decade == 1980) {
            contexts.add(createEraContext(1980, 1980, 1989, "economy", "万元户", "改革开放后第一批富裕起来的家庭被称为'万元户'。"));
            contexts.add(createEraContext(1980, 1980, 1989, "technology", "黑白电视普及", "黑白电视机开始进入普通家庭。"));
            contexts.add(createEraContext(1980, 1980, 1989, "culture", "流行音乐兴起", "港台流行音乐开始在内地流行。"));
        }

        return contexts;
    }

    private EraContext createEraContext(Integer decade, Integer yearStart, Integer yearEnd, String category, String title, String content) {
        return createEraContextWithKeywords(decade, yearStart, yearEnd, category, title, content, null, null, 0.8f);
    }

    private EraContext createEraContextWithKeywords(Integer decade, Integer yearStart, Integer yearEnd, 
            String category, String title, String content, String keywords, String region, float importance) {
        EraContext context = new EraContext();
        context.setEraName(decade + "年代");
        context.setDecade(decade);
        context.setYearStart(yearStart);
        context.setYearEnd(yearEnd);
        context.setCategory(category);
        context.setTitle(title);
        context.setContent(content);
        context.setSummary(content.length() > 80 ? content.substring(0, 77) + "..." : content);
        context.setKeywords(keywords);
        context.setRegion(region);
        context.setImportance(importance);
        context.setSource("default");
        return context;
    }

    private List<EraContext> buildDefaultEraContexts() {
        List<EraContext> contexts = new ArrayList<>();

        contexts.add(createEraContextWithKeywords(1950, 1949, 1949, "historical_event", 
                "新中国成立", 
                "1949年10月1日，中华人民共和国成立，长春这座城市也迎来了新的时代。一汽的建设、电影厂的发展，都成为这座城市的新记忆。",
                "新中国,国庆,长春,一汽,电影,解放",
                "长春", 1.0f));

        contexts.add(createEraContextWithKeywords(1950, 1953, 1956, "technology", 
                "第一汽车制造厂建厂", 
                "1953年一汽在长春奠基，1956年第一辆解放牌卡车下线，长春成为中国汽车工业的摇篮。那辆墨绿色的解放卡车，承载着多少长春人的骄傲与梦想。",
                "一汽,解放卡车,汽车,第一辆,墨绿色,汽车厂,创业大街,东风大街",
                "长春", 1.0f));

        contexts.add(createEraContextWithKeywords(1950, 1950, 1955, "culture", 
                "长影制片厂", 
                "长春电影制片厂，新中国电影的摇篮。《白毛女》《刘三姐》《上甘岭》，那些经典电影陪伴了几代人的成长。在那个没有电视的年代，电影就是最珍贵的精神食粮。",
                "长影,电影制片厂,白毛女,刘三姐,上甘岭,红色电影,胶片,放映机",
                "长春", 1.0f));

        contexts.add(createEraContextWithKeywords(1950, 1950, 1959, "family_life", 
                "东北大棉袄", 
                "在寒冷的东北冬天，一件厚厚的大棉袄是必须的。蓝黑色的棉布，里面絮着厚厚的棉花，穿在身上既暖和又踏实。那种沉甸甸的温暖，是现在羽绒服无法比拟的。",
                "大棉袄,棉裤,棉鞋,军大衣,蓝布,黑布,棉花,补丁,纳鞋底",
                "东北", 0.9f));

        contexts.add(createEraContextWithKeywords(1950, 1950, 1959, "food", 
                "粗粮细做", 
                "那个年代的主食以粗粮为主。窝窝头、玉米面饼子、高粱米饭，虽然粗糙，但变着花样做也能吃出滋味。贴饼子熬小鱼，更是东北人家的家常菜。",
                "窝窝头,玉米面,高粱米,贴饼子,熬小鱼,粗粮,苞米面,大碴子粥",
                "东北", 0.9f));

        contexts.add(createEraContextWithKeywords(1960, 1966, 1976, "family_life", 
                "平房大杂院", 
                "那时长春人大多住平房，几家共用一个院子。每天清晨，烟囱里冒起的炊烟，邻居们的问候声，孩子们的打闹声，构成了最温暖的生活画卷。",
                "平房,大杂院,烟囱,炊烟,邻居,火炕,土坯房,砖墙,院子",
                "长春", 1.0f));

        contexts.add(createEraContextWithKeywords(1960, 1960, 1969, "technology", 
                "蜂窝煤炉", 
                "冬天取暖全靠蜂窝煤炉。每天早上生炉子是一门技术活，引火、加煤、封火，样样都得讲究。那红红的炉火，温暖了多少东北家庭的寒冬。",
                "蜂窝煤,煤炉,生火,封火,烟筒,煤灰,劈柴,引火,煤球",
                "东北", 1.0f));

        contexts.add(createEraContextWithKeywords(1960, 1960, 1969, "food", 
                "酸菜缸与渍酸菜", 
                "东北人家家都有一口酸菜缸。秋末冬初，把大白菜洗净、烫过、码进缸里，撒上盐，压上石头。一个月后，酸香扑鼻的酸菜就成了整个冬天的主菜。",
                "酸菜缸,渍酸菜,大白菜,腌酸菜,酸菜白肉,杀猪菜,酸香味,石头压缸",
                "东北", 1.0f));

        contexts.add(createEraContextWithKeywords(1960, 1960, 1969, "culture", 
                "露天电影", 
                "夏天傍晚，厂子里或者学校操场会放露天电影。早早搬着小凳子去占位置，孩子们在银幕前后跑跳。那束从放映机射向银幕的光，照亮了多少童年的梦想。",
                "露天电影,放映机,银幕,小凳子,占位置,黑白片,战斗片,新闻简报",
                "长春", 1.0f));

        contexts.add(createEraContextWithKeywords(1960, 1960, 1969, "fashion", 
                "的确良衬衫", 
                "的确良（涤纶）是那个年代最时髦的布料。穿一件的确良衬衫，笔挺又有型，洗了也不皱，是多少人梦寐以求的新衣。那种光滑的质感，是身份的象征。",
                "的确良,涤纶,衬衫,军便服,中山装,蓝制服,绿军装,红卫兵袖章",
                "东北", 0.9f));

        contexts.add(createEraContextWithKeywords(1960, 1960, 1969, "food", 
                "大白兔奶糖", 
                "大白兔奶糖是那个年代最珍贵的糖果。奶香味浓郁，糖纸洁白可爱。谁家孩子能吃上大白兔，是值得炫耀的事。那甜甜的奶香味，是童年最甜蜜的记忆。",
                "大白兔,奶糖,糖纸,奶香味,送礼,过年,拜年,满月酒",
                "全国", 1.0f));

        contexts.add(createEraContextWithKeywords(1960, 1960, 1969, "economy", 
                "粮票布票", 
                "计划经济年代，什么都要票。粮票、布票、油票、肉票，揣在怀里像宝贝一样。去供销社买东西，有钱没票也买不着。那一张张小小的票证，是那个时代的缩影。",
                "粮票,布票,油票,肉票,票证,供销社,定量供应,副食本",
                "全国", 0.9f));

        contexts.add(createEraContextWithKeywords(1970, 1970, 1979, "work_life", 
                "进厂当工人", 
                "在长春，进一汽当工人是最荣耀的事。穿着蓝色的工作服，戴着工人帽，骑着自行车上下班。工厂里的大喇叭、食堂里的饭香、澡堂里的热气，构成了那个年代最真实的生活。",
                "一汽工人,工作服,工人帽,自行车,工厂食堂,大喇叭,班组,师傅带徒弟",
                "长春", 1.0f));

        contexts.add(createEraContextWithKeywords(1970, 1970, 1979, "family_life", 
                "火炕热乎", 
                "东北的冬天离不开火炕。晚上一家人围坐在热炕上，唠嗑、纳鞋底、听广播。炕头最暖和的位置总是让给老人。那种从脚底暖到心头的感觉，是现在暖气无法替代的。",
                "火炕,热乎,炕头,炕梢,火墙,烟筒,烧炕,扒炕,烀地瓜",
                "东北", 1.0f));

        contexts.add(createEraContextWithKeywords(1970, 1970, 1979, "technology", 
                "半导体收音机", 
                "一台半导体收音机，是家里最贵重的电器之一。每天收听新闻、天气预报、广播剧。小喇叭开始广播啦——这句话，是多少孩子每天最期待的声音。",
                "半导体,收音机,广播,小喇叭,刘兰芳,单田芳,评书,红灯记",
                "全国", 1.0f));

        contexts.add(createEraContextWithKeywords(1970, 1970, 1979, "fashion", 
                "三大件", 
                "手表、自行车、缝纫机，是结婚的三大件。一块上海牌手表，一辆永久牌自行车，一台蜜蜂牌缝纫机，是那个年代最风光的嫁妆。",
                "手表,自行车,缝纫机,上海牌,永久牌,蜜蜂牌,三大件,嫁妆",
                "全国", 0.9f));

        contexts.add(createEraContextWithKeywords(1970, 1970, 1979, "food", 
                "杀年猪", 
                "腊月里杀年猪，是东北农村最热闹的事。请来邻居帮忙，杀猪、褪毛、分肉。当天晚上吃杀猪菜，酸菜白肉血肠，热腾腾的铁锅，热闹闹的氛围。",
                "杀年猪,杀猪菜,酸菜白肉,血肠,烀肉,灌血肠,分肉,腊月",
                "东北", 1.0f));

        contexts.add(createEraContextWithKeywords(1980, 1980, 1989, "technology", 
                "黑白电视机", 
                "12寸黑白电视机开始进入普通家庭。每到晚上，邻居们挤在小小的房间里看《霍元甲》《上海滩》。那闪烁的黑白画面，是多少人家饭后的欢乐时光。",
                "黑白电视,12寸,霍元甲,上海滩,陈真,射雕英雄传,天线,雪花",
                "全国", 1.0f));

        contexts.add(createEraContextWithKeywords(1980, 1980, 1989, "fashion", 
                "喇叭裤与蛤蟆镜", 
                "年轻人开始追求时尚。喇叭裤裤脚宽宽，走起路来呼呼生风。蛤蟆镜戴着很酷，往往还贴着商标。留着长发，提着双卡录音机，是那个年代最潮的造型。",
                "喇叭裤,蛤蟆镜,长发,录音机,迪斯科,邓丽君,港台歌曲,霹雳舞",
                "全国", 1.0f));

        contexts.add(createEraContextWithKeywords(1980, 1980, 1989, "food", 
                "冰棒与冰棍", 
                "夏天最盼望的是卖冰棒的吆喝声。绿豆冰棒、橘子汽水、奶油雪糕，几分钱一支。买一支攥在手里，舔着吃，那种冰凉的甜，是夏天最美好的记忆。",
                "冰棒,冰棍,绿豆冰棒,橘子汽水,奶油雪糕,水果糖,卖冰棒的,推自行车",
                "全国", 1.0f));

        contexts.add(createEraContextWithKeywords(1980, 1980, 1989, "family_life", 
                "筒子楼", 
                "很多家庭搬进了筒子楼。一条长长的走廊，两边是一个个房间。公共厨房、公共水房、公共厕所。做饭时整条走廊飘着油烟味，邻居们边炒菜边聊天，热闹极了。",
                "筒子楼,走廊,公共厨房,公共水房,油烟味,排队做饭,集体宿舍,家属楼",
                "全国", 0.9f));

        contexts.add(createEraContextWithKeywords(1980, 1980, 1989, "work_life", 
                "下海经商", 
                "改革开放带来了新的机会。有人辞去公职下海经商，有人摆起了地摊。红旗街、重庆路的市场越来越热闹。个体户、万元户，成为那个时代的新名词。",
                "下海,个体户,万元户,摆地摊,重庆路,红旗街,批发市场,倒爷",
                "长春", 0.9f));

        contexts.add(createEraContextWithKeywords(1990, 1990, 1999, "technology", 
                "彩色电视与VCD", 
                "彩电开始普及，21寸直角平面是最受欢迎的。VCD机也出现了，租碟回家看电影成为新的娱乐方式。《泰坦尼克号》《古惑仔》，都是那个年代的热门碟片。",
                "彩电,VCD,租碟,泰坦尼克号,古惑仔,遥控器,有线电视,闭路电视",
                "全国", 1.0f));

        contexts.add(createEraContextWithKeywords(1990, 1990, 1999, "technology", 
                "BP机与大哥大", 
                "腰间别着BP机（呼机），有人呼了就赶紧找电话回。有钱的老板手里拿着大哥大，砖头一样大，走到哪里都是焦点。移动通信开始改变人们的生活。",
                "BP机,大哥大,呼机,数字机,汉显,公用电话,回电话,摩托罗拉",
                "全国", 1.0f));

        contexts.add(createEraContextWithKeywords(1990, 1990, 1999, "food", 
                "街边小吃", 
                "街边小吃越来越多。烤羊肉串的烟味飘香，铁板鱿鱼滋滋作响，麻辣烫热气腾腾。晚上的夜市热闹非凡，炸串、烤冷面、炒粉，都是长春人爱吃的。",
                "烤串,铁板鱿鱼,麻辣烫,炸串,烤冷面,炒粉,夜市,路边摊",
                "长春", 1.0f));

        contexts.add(createEraContextWithKeywords(1990, 1990, 1999, "culture", 
                "春晚与二人转", 
                "每年春节联欢晚会是必看的。赵本山、巩汉林的小品让人笑不停。二人转在东北更是受欢迎，刘老根大舞台一票难求。东北人的幽默，从来都是从骨子里透出来的。",
                "春晚,赵本山,巩汉林,二人转,刘老根,小沈阳,小品,东北幽默",
                "东北", 1.0f));

        contexts.add(createEraContextWithKeywords(2000, 2000, 2009, "technology", 
                "手机与电脑", 
                "手机越来越普及，从功能机到智能机。电脑也开始进入家庭，Windows XP、QQ聊天、网上冲浪，互联网时代到来了。网吧里坐满了年轻人，聊QQ、玩游戏、看电影。",
                "手机,电脑,Windows XP,QQ,上网,网吧,聊天,游戏",
                "全国", 1.0f));

        contexts.add(createEraContextWithKeywords(2000, 2000, 2009, "family_life", 
                "搬进新楼房", 
                "越来越多的家庭搬进了新楼房。集中供暖、上下水方便、卫生间在屋里，生活质量大大提高。但也少了老邻居间的那份热闹，那种推门就进的亲切感。",
                "新楼房,集中供暖,单元楼,防盗门,电梯,小区,物业费,搬家",
                "全国", 0.9f));

        contexts.add(createEraContextWithKeywords(2000, 2000, 2009, "food", 
                "网购与外卖", 
                "淘宝、京东等网购平台出现了，足不出户就能买遍全国。后来外卖也兴起了，手机一点，美食送到家。生活越来越方便，但也少了逛街的那份乐趣。",
                "淘宝,网购,支付宝,外卖,快递,电商,货到付款,包邮",
                "全国", 0.9f));

        return contexts;
    }

    private Map<String, Object> convertToMap(EraContext context) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", context.getId());
        map.put("eraName", context.getEraName());
        map.put("decade", context.getDecade());
        map.put("yearStart", context.getYearStart());
        map.put("yearEnd", context.getYearEnd());
        map.put("category", context.getCategory());
        map.put("title", context.getTitle());
        map.put("content", context.getContent());
        map.put("summary", context.getSummary());
        map.put("keywords", StringUtils.hasText(context.getKeywords()) ? Arrays.asList(context.getKeywords().split(",")) : null);
        map.put("importance", context.getImportance());
        map.put("source", context.getSource());
        return map;
    }

    private String formatDuration(Integer seconds) {
        if (seconds == null || seconds < 0) {
            return "未知";
        }

        int hours = seconds / 3600;
        int minutes = (seconds % 3600) / 60;
        int secs = seconds % 60;

        if (hours > 0) {
            return String.format("%d小时%d分钟", hours, minutes);
        } else if (minutes > 0) {
            return String.format("%d分钟%d秒", minutes, secs);
        } else {
            return String.format("%d秒", secs);
        }
    }
}
