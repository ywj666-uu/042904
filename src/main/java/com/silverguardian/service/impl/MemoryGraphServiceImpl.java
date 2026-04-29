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

        String actualTopic = topic != null ? topic : "生活";
        String actualDecade = decade != null ? decade + "年代" : "过去";

        String[] templates = {
                "您还记得%s的%s吗？能和我聊聊那时的故事吗？",
                "说起%s，您印象最深的是什么？",
                "%s发生了什么让您难忘的事？",
                "和我聊聊您%s的%s吧。"
        };

        String template = templates[new Random().nextInt(templates.length)];

        if (template.contains("%s%s") || (template.indexOf("%s") != template.lastIndexOf("%s"))) {
            return String.format(template, actualDecade, actualTopic);
        } else if (template.contains("%s")) {
            if (decade != null) {
                return String.format(template, actualDecade);
            } else {
                return String.format(template, actualTopic);
            }
        }

        return "和我聊聊您过去的故事吧。";
    }

    private String generateFollowUpPrompt(String userResponse, String currentContext) {
        if (!StringUtils.hasText(userResponse)) {
            return "还有什么想和我分享的吗？";
        }

        String lowerResponse = userResponse.toLowerCase();

        if (lowerResponse.contains("开心") || lowerResponse.contains("高兴") || lowerResponse.contains("快乐")) {
            return "听起来那是个开心的时刻！能再多讲讲当时的细节吗？";
        }
        if (lowerResponse.contains("难过") || lowerResponse.contains("伤心") || lowerResponse.contains("悲伤")) {
            return "我理解，那一定是个难忘的时刻。您愿意再多说说吗？";
        }
        if (lowerResponse.contains("难忘") || lowerResponse.contains("印象深刻")) {
            return "是什么让这件事让您这么难忘？";
        }
        if (lowerResponse.contains("那时") || lowerResponse.contains("当时")) {
            return "那时的生活是怎样的？和现在有什么不同？";
        }

        String[] followUps = {
                "那之后呢？还有什么相关的故事吗？",
                "当时您的感受是怎样的？",
                "这件事对您后来有什么影响？",
                "和我再多讲讲当时的细节吧。"
        };

        return followUps[new Random().nextInt(followUps.length)];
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
        EraContext context = new EraContext();
        context.setEraName(decade + "年代");
        context.setDecade(decade);
        context.setYearStart(yearStart);
        context.setYearEnd(yearEnd);
        context.setCategory(category);
        context.setTitle(title);
        context.setContent(content);
        context.setSummary(content.substring(0, Math.min(content.length(), 50)));
        context.setImportance(0.8f);
        context.setSource("default");
        return context;
    }

    private List<EraContext> buildDefaultEraContexts() {
        List<EraContext> contexts = new ArrayList<>();

        contexts.add(createEraContext(1950, 1949, 1949, "historical_event", "新中国成立", "1949年10月1日，中华人民共和国成立，中国人民从此站起来了。"));
        contexts.add(createEraContext(1950, 1950, 1953, "historical_event", "抗美援朝", "中国人民志愿军赴朝作战，保家卫国。"));
        contexts.add(createEraContext(1950, 1950, 1952, "economy", "土地改革", "废除封建土地制度，实现耕者有其田。"));

        contexts.add(createEraContext(1960, 1966, 1976, "social_change", "文化大革命", "对中国社会产生深远影响的政治运动。"));
        contexts.add(createEraContext(1960, 1968, 1978, "social_change", "上山下乡运动", "知识青年到农村接受贫下中农再教育。"));
        contexts.add(createEraContext(1960, 1959, 1961, "economy", "三年困难时期", "经济困难，物资匮乏。"));
        contexts.add(createEraContext(1960, 1964, 1964, "technology", "第一颗原子弹爆炸", "1964年中国第一颗原子弹爆炸成功。"));

        contexts.add(createEraContext(1970, 1978, 1978, "social_change", "改革开放", "十一届三中全会开启改革开放新时期。"));
        contexts.add(createEraContext(1970, 1977, 1977, "education", "恢复高考", "高考制度恢复，改变无数人的命运。"));
        contexts.add(createEraContext(1970, 1970, 1979, "family_life", "三大件", "手表、自行车、缝纫机是结婚标配。"));
        contexts.add(createEraContext(1970, 1970, 1979, "economy", "粮票布票", "计划经济时期的票证制度。"));

        contexts.add(createEraContext(1980, 1980, 1989, "economy", "万元户", "改革开放后第一批富裕家庭。"));
        contexts.add(createEraContext(1980, 1980, 1989, "technology", "黑白电视", "电视机进入普通家庭。"));
        contexts.add(createEraContext(1980, 1980, 1989, "culture", "港台流行歌", "邓丽君、谭咏麟等歌手风靡内地。"));
        contexts.add(createEraContext(1980, 1980, 1989, "fashion", "喇叭裤", "年轻人追求的时尚潮流。"));

        contexts.add(createEraContext(1990, 1992, 1992, "economy", "邓小平南巡", "推动改革开放进入新阶段。"));
        contexts.add(createEraContext(1990, 1990, 1999, "economy", "下海经商", "公务员辞职从商成为潮流。"));
        contexts.add(createEraContext(1990, 1990, 1999, "technology", "彩电冰箱", "家电成为家庭标配。"));
        contexts.add(createEraContext(1990, 1990, 1999, "culture", "四大天王", "香港乐坛的黄金时代。"));

        contexts.add(createEraContext(2000, 2000, 2009, "technology", "互联网普及", "互联网开始改变人们的生活。"));
        contexts.add(createEraContext(2000, 2000, 2009, "technology", "手机普及", "移动通讯进入千家万户。"));
        contexts.add(createEraContext(2000, 2001, 2001, "economy", "加入WTO", "中国加入世界贸易组织。"));
        contexts.add(createEraContext(2000, 2008, 2008, "sports", "北京奥运", "2008年北京奥运会成功举办。"));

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
