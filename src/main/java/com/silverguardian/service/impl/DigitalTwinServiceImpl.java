package com.silverguardian.service.impl;

import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.silverguardian.dto.DigitalTwinDTO;
import com.silverguardian.dto.EmotionTrendDTO;
import com.silverguardian.dto.RiskProfileDTO;
import com.silverguardian.entity.*;
import com.silverguardian.mapper.*;
import com.silverguardian.service.DigitalTwinService;
import com.silverguardian.service.VoiceEmotionAnalysisService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class DigitalTwinServiceImpl implements DigitalTwinService {

    private final FamilyConnectionMapper familyConnectionMapper;
    private final EmotionalProfileMapper emotionalProfileMapper;
    private final EmotionSimulationMapper emotionSimulationMapper;
    private final InsightGenerationMapper insightGenerationMapper;
    private final VoiceEmotionRecordMapper voiceEmotionRecordMapper;
    private final EmotionTrendMapper emotionTrendMapper;
    private final DepressionRiskProfileMapper depressionRiskProfileMapper;
    private final UserMapper userMapper;
    private final VoiceEmotionAnalysisService voiceEmotionAnalysisService;

    private static final String CODE_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final int CODE_LENGTH = 6;

    private static final Map<String, String> SCENARIO_REACTIONS = new LinkedHashMap<>();
    private static final Map<String, String> SCENARIO_RECOMMENDATIONS = new LinkedHashMap<>();
    private static final Map<String, List<String>> SCENARIO_AVOIDANCES = new LinkedHashMap<>();

    static {
        SCENARIO_REACTIONS.put("family_gathering", "withdrawal");
        SCENARIO_REACTIONS.put("medical_visit", "anxiety");
        SCENARIO_REACTIONS.put("technology_issue", "frustration");
        SCENARIO_REACTIONS.put("memory_trigger", "sadness");
        SCENARIO_REACTIONS.put("social_interaction", "anxiety");
        SCENARIO_REACTIONS.put("daily_life", "uncertain");
        SCENARIO_REACTIONS.put("financial_matter", "anxiety");
        SCENARIO_REACTIONS.put("health_decline", "sadness");
        SCENARIO_REACTIONS.put("loss_of_friend", "sadness");
        SCENARIO_REACTIONS.put("loneliness", "sadness");
        SCENARIO_REACTIONS.put("holiday_season", "mixed");
        SCENARIO_REACTIONS.put("birthday", "mixed");

        SCENARIO_RECOMMENDATIONS.put("family_gathering", "提前告知聚会计划，给予充分准备时间；保持环境安静舒适；尊重老人的节奏，不要强迫社交；准备熟悉的食物和话题。");
        SCENARIO_RECOMMENDATIONS.put("medical_visit", "提前了解就诊流程并详细告知；陪同就诊，代为记录医生建议；准备好既往病史和用药清单；就诊后耐心讲解注意事项。");
        SCENARIO_RECOMMENDATIONS.put("technology_issue", "保持耐心，用简单易懂的语言讲解；分步演示，边做边说；写下来或录屏方便回顾；避免使用专业术语，用生活化的比喻。");
        SCENARIO_RECOMMENDATIONS.put("memory_trigger", "耐心倾听，不要打断；适当提问引导回忆，但不要追问；表达共情和理解；如果老人情绪激动，给予陪伴和安慰。");
        SCENARIO_RECOMMENDATIONS.put("social_interaction", "从熟悉的话题开始，如天气、饮食、健康；主动分享自己的生活，降低老人表达压力；观察老人的精力状态，适时结束；真诚赞美，让老人感受到价值。");
    }

    @Override
    public String generateConnectionCode(Long elderUserId) {
        StringBuilder code = new StringBuilder();
        Random random = ThreadLocalRandom.current();
        for (int i = 0; i < CODE_LENGTH; i++) {
            code.append(CODE_CHARS.charAt(random.nextInt(CODE_CHARS.length())));
        }
        return code.toString();
    }

    @Override
    @Transactional
    public FamilyConnection createConnectionRequest(DigitalTwinDTO.ConnectionRequestDTO request) {
        String code = generateConnectionCode(request.getGuardianUserId());

        FamilyConnection connection = new FamilyConnection();
        connection.setGuardianUserId(request.getGuardianUserId());
        connection.setRelationType(request.getRelationType());
        connection.setRelationName(request.getRelationName());
        connection.setConnectionStatus(FamilyConnection.ConnectionStatus.PENDING.getCode());
        connection.setCanViewEmotionData(request.getCanViewEmotionData() != null ? request.getCanViewEmotionData() : true);
        connection.setCanReceiveAlerts(request.getCanReceiveAlerts() != null ? request.getCanReceiveAlerts() : true);
        connection.setConfirmationCode(code);
        connection.setNote(request.getNote());
        connection.setIsPrimaryGuardian(false);

        familyConnectionMapper.insert(connection);

        log.info("已创建家庭连接请求: guardianUserId={}, code={}", request.getGuardianUserId(), code);
        return connection;
    }

    @Override
    @Transactional
    public FamilyConnection confirmConnection(DigitalTwinDTO.ConnectionConfirmDTO confirmDTO, Long elderUserId) {
        Optional<FamilyConnection> connectionOpt = familyConnectionMapper.findByConfirmationCode(confirmDTO.getConfirmationCode());

        if (connectionOpt.isEmpty()) {
            throw new RuntimeException("无效的确认码");
        }

        FamilyConnection connection = connectionOpt.get();

        if (Boolean.TRUE.equals(confirmDTO.getAccept())) {
            connection.setElderUserId(elderUserId);
            connection.setConnectionStatus(FamilyConnection.ConnectionStatus.ACTIVE.getCode());
            connection.setConnectedAt(LocalDateTime.now());
            connection.setConfirmedAt(LocalDateTime.now());

            if (confirmDTO.getCanViewEmotionData() != null) {
                connection.setCanViewEmotionData(confirmDTO.getCanViewEmotionData());
            }
            if (confirmDTO.getCanReceiveAlerts() != null) {
                connection.setCanReceiveAlerts(confirmDTO.getCanReceiveAlerts());
            }

            Integer primaryCount = familyConnectionMapper.countPrimaryGuardians(elderUserId);
            if (primaryCount == null || primaryCount == 0) {
                connection.setIsPrimaryGuardian(true);
            }
        } else {
            connection.setConnectionStatus(FamilyConnection.ConnectionStatus.DECLINED.getCode());
        }

        familyConnectionMapper.updateById(connection);

        log.info("家庭连接已确认: connectionId={}, accepted={}", connection.getId(), confirmDTO.getAccept());
        return connection;
    }

    @Override
    @Transactional
    public void suspendConnection(Long connectionId, Long guardianUserId) {
        FamilyConnection connection = familyConnectionMapper.selectById(connectionId);
        if (connection == null) {
            throw new RuntimeException("连接不存在");
        }

        if (!guardianUserId.equals(connection.getGuardianUserId())) {
            throw new RuntimeException("无权操作此连接");
        }

        connection.setConnectionStatus(FamilyConnection.ConnectionStatus.SUSPENDED.getCode());
        familyConnectionMapper.updateById(connection);

        log.info("家庭连接已暂停: connectionId={}", connectionId);
    }

    @Override
    @Transactional
    public void removeConnection(Long connectionId, Long userId) {
        FamilyConnection connection = familyConnectionMapper.selectById(connectionId);
        if (connection == null) {
            return;
        }

        if (!userId.equals(connection.getGuardianUserId()) && !userId.equals(connection.getElderUserId())) {
            throw new RuntimeException("无权操作此连接");
        }

        connection.setConnectionStatus(FamilyConnection.ConnectionStatus.REMOVED.getCode());
        connection.setIsDeleted(true);
        familyConnectionMapper.updateById(connection);

        log.info("家庭连接已移除: connectionId={}", connectionId);
    }

    @Override
    public List<DigitalTwinDTO.FamilyConnectionDTO> getGuardianConnections(Long guardianUserId) {
        List<FamilyConnection> connections = familyConnectionMapper.findByGuardianUserId(guardianUserId);
        return connections.stream().map(this::convertToConnectionDTO).collect(Collectors.toList());
    }

    @Override
    public List<DigitalTwinDTO.FamilyConnectionDTO> getElderConnections(Long elderUserId) {
        List<FamilyConnection> connections = familyConnectionMapper.findByElderUserId(elderUserId);
        return connections.stream().map(this::convertToConnectionDTO).collect(Collectors.toList());
    }

    @Override
    public DigitalTwinDTO.GuardianDashboardDTO getGuardianDashboard(Long guardianUserId) {
        DigitalTwinDTO.GuardianDashboardDTO dashboard = new DigitalTwinDTO.GuardianDashboardDTO();
        dashboard.setGuardianUserId(guardianUserId);

        List<FamilyConnection> connections = familyConnectionMapper.findActiveByGuardianUserId(guardianUserId);
        List<DigitalTwinDTO.ElderSummaryDTO> elders = new ArrayList<>();
        int totalUnread = 0;
        int totalAlerts = 0;

        for (FamilyConnection connection : connections) {
            if (connection.getElderUserId() != null) {
                DigitalTwinDTO.ElderSummaryDTO summary = getElderSummary(connection.getElderUserId());
                elders.add(summary);

                if (summary.getUnreadInsights() != null) {
                    totalUnread += summary.getUnreadInsights();
                }
                if (summary.getAlertsLast7Days() != null) {
                    totalAlerts += summary.getAlertsLast7Days();
                }
            }
        }

        dashboard.setElders(elders);
        dashboard.setTotalElders(elders.size());
        dashboard.setTotalUnreadInsights(totalUnread);
        dashboard.setTotalAlertsLast7Days(totalAlerts);

        if (!connections.isEmpty()) {
            List<InsightGeneration> recentInsights = insightGenerationMapper.findByGuardianUserId(guardianUserId);
            if (!recentInsights.isEmpty()) {
                dashboard.setRecentInsights(
                        recentInsights.stream()
                                .limit(5)
                                .map(this::convertToInsightDTO)
                                .collect(Collectors.toList())
                );
            }
        }

        dashboard.setOverallFamilyStatus(calculateOverallFamilyStatus(elders));

        return dashboard;
    }

    @Override
    public DigitalTwinDTO.ElderSummaryDTO getElderSummary(Long elderUserId) {
        DigitalTwinDTO.ElderSummaryDTO summary = new DigitalTwinDTO.ElderSummaryDTO();
        summary.setElderUserId(elderUserId);

        User user = userMapper.selectById(elderUserId);
        if (user != null) {
            summary.setName(user.getNickname() != null ? user.getNickname() : user.getUsername());
            summary.setAvatar(user.getAvatar());
        }

        Optional<EmotionalProfile> latestProfile = emotionalProfileMapper.findLatestByUserId(elderUserId);
        if (latestProfile.isPresent()) {
            EmotionalProfile profile = latestProfile.get();
            summary.setLastUpdate(profile.getProfileDate());
            summary.setDominantEmotion(profile.getDominantEmotion());
        } else {
            summary.setLastUpdate(LocalDate.now());
            summary.setDominantEmotion("neutral");
        }

        RiskProfileDTO riskProfile = voiceEmotionAnalysisService.generateRiskProfile(elderUserId);
        summary.setOverallRiskScore(riskProfile.getOverallRiskScore());
        summary.setRiskLevel(riskProfile.getRiskLevel());

        summary.setOverallStatus(calculateOverallStatus(riskProfile.getRiskLevel()));

        int unreadCount = insightGenerationMapper.countUnreadByGuardianUserId(elderUserId);
        summary.setUnreadInsights(unreadCount);

        summary.setAlertsLast7Days(voiceEmotionAnalysisService.countRecentAlerts(elderUserId, 7));

        summary.setTrendDirection(estimateTrendDirection(elderUserId));

        return summary;
    }

    @Override
    public DigitalTwinDTO.EmotionalSnapshotDTO getEmotionalSnapshot(Long elderUserId, LocalDate date) {
        if (date == null) {
            date = LocalDate.now();
        }

        Optional<EmotionalProfile> profileOpt = emotionalProfileMapper.findByUserIdAndDate(elderUserId, date);

        if (profileOpt.isPresent()) {
            return convertToSnapshotDTO(profileOpt.get());
        }

        return buildEmotionalProfileFromHistory(elderUserId, 7);
    }

    @Override
    public DigitalTwinDTO.EmotionTrendViewDTO getEmotionTrend(Long elderUserId, LocalDate startDate, LocalDate endDate) {
        DigitalTwinDTO.EmotionTrendViewDTO trendView = new DigitalTwinDTO.EmotionTrendViewDTO();
        trendView.setElderUserId(elderUserId);
        trendView.setStartDate(startDate);
        trendView.setEndDate(endDate);

        List<EmotionTrend> trends = emotionTrendMapper.findByUserIdAndDateRange(elderUserId, startDate, endDate);

        List<LocalDate> dates = new ArrayList<>();
        List<Double> depression = new ArrayList<>();
        List<Double> anxiety = new ArrayList<>();
        List<Double> sadness = new ArrayList<>();
        List<Double> happiness = new ArrayList<>();
        List<Double> stability = new ArrayList<>();

        double totalDepression = 0.0;
        double totalAnxiety = 0.0;
        double totalHappiness = 0.0;
        int count = 0;

        for (EmotionTrend trend : trends) {
            dates.add(trend.getTrendDate());
            depression.add(trend.getAvgDepressionScore() != null ? trend.getAvgDepressionScore().doubleValue() : 0.0);
            anxiety.add(trend.getAvgAnxietyScore() != null ? trend.getAvgAnxietyScore().doubleValue() : 0.0);
            sadness.add(trend.getAvgSadnessScore() != null ? trend.getAvgSadnessScore().doubleValue() : 0.0);
            happiness.add(trend.getAvgHappinessScore() != null ? trend.getAvgHappinessScore().doubleValue() : 0.0);
            stability.add(trend.getStabilityScore() != null ? trend.getStabilityScore().doubleValue() : 0.5);

            if (trend.getAvgDepressionScore() != null) {
                totalDepression += trend.getAvgDepressionScore().doubleValue();
                count++;
            }
            if (trend.getAvgAnxietyScore() != null) {
                totalAnxiety += trend.getAvgAnxietyScore().doubleValue();
            }
            if (trend.getAvgHappinessScore() != null) {
                totalHappiness += trend.getAvgHappinessScore().doubleValue();
            }
        }

        trendView.setDates(dates);
        trendView.setDepressionScores(depression);
        trendView.setAnxietyScores(anxiety);
        trendView.setSadnessScores(sadness);
        trendView.setHappinessScores(happiness);
        trendView.setStabilityScores(stability);

        if (count > 0) {
            trendView.setAvgDepression(BigDecimal.valueOf(round(totalDepression / count, 4)));
            trendView.setAvgAnxiety(BigDecimal.valueOf(round(totalAnxiety / count, 4)));
            trendView.setAvgHappiness(BigDecimal.valueOf(round(totalHappiness / count, 4)));
        } else {
            trendView.setAvgDepression(BigDecimal.ZERO);
            trendView.setAvgAnxiety(BigDecimal.ZERO);
            trendView.setAvgHappiness(BigDecimal.ZERO);
        }

        trendView.setOverallTrend(estimateTrendDirectionFromScores(depression));

        return trendView;
    }

    @Override
    public DigitalTwinDTO.EmotionTrendViewDTO getEmotionTrendLastNDays(Long elderUserId, Integer days) {
        LocalDate endDate = LocalDate.now();
        LocalDate startDate = endDate.minusDays(days != null ? days : 30);
        return getEmotionTrend(elderUserId, startDate, endDate);
    }

    @Override
    public DigitalTwinDTO.RiskProfileForGuardianDTO getRiskProfileForGuardian(Long elderUserId) {
        RiskProfileDTO profile = voiceEmotionAnalysisService.generateRiskProfile(elderUserId);

        DigitalTwinDTO.RiskProfileForGuardianDTO guardianDTO = new DigitalTwinDTO.RiskProfileForGuardianDTO();
        guardianDTO.setElderUserId(elderUserId);
        guardianDTO.setProfileDate(LocalDate.now());
        guardianDTO.setOverallRiskScore(profile.getOverallRiskScore());
        guardianDTO.setRiskLevel(profile.getRiskLevel());
        guardianDTO.setRiskLevelName(getRiskLevelName(profile.getRiskLevel()));
        guardianDTO.setAlertCountLast7Days(profile.getAlertCountLast7Days());
        guardianDTO.setKeyIndicators(profile.getKeyIndicators());
        guardianDTO.setRecommendedAction(profile.getRecommendedAction());
        guardianDTO.setFollowUpPriority(profile.getFollowUpPriority());
        guardianDTO.setFollowUpPriorityName(getFollowUpPriorityName(profile.getFollowUpPriority()));
        guardianDTO.setNeedsGuardianNotification(voiceEmotionAnalysisService.needsGuardianNotification(profile));
        guardianDTO.setDaysOfData(profile.getDaysOfData());

        DigitalTwinDTO.EmotionScore score = new DigitalTwinDTO.EmotionScore();
        score.setDepression(profile.getAvgDepressionFromVoice());
        score.setAnxiety(profile.getAvgAnxietyFromVoice());
        guardianDTO.setAvgEmotionScores(score);

        return guardianDTO;
    }

    @Override
    @Transactional
    public DigitalTwinDTO.EmotionSimulationResult simulateEmotion(DigitalTwinDTO.EmotionSimulationRequest request) {
        String scenarioType = request.getScenarioType() != null ? request.getScenarioType() : "other";

        EmotionalProfile profile = null;
        Optional<EmotionalProfile> profileOpt = emotionalProfileMapper.findLatestByUserId(request.getElderUserId());
        if (profileOpt.isPresent()) {
            profile = profileOpt.get();
        }

        EmotionSimulation simulation = new EmotionSimulation();
        simulation.setElderUserId(request.getElderUserId());
        simulation.setScenarioType(scenarioType);
        simulation.setScenarioDescription(request.getScenarioDescription());
        simulation.setInputEvent(request.getInputEvent());
        simulation.setInputEventDetails(request.getInputEventDetails());
        simulation.setContext(request.getContext());

        Map<String, BigDecimal> scores = calculateSimulatedEmotions(scenarioType, profile, request);
        simulation.setSimulatedDepressionScore(scores.get("depression"));
        simulation.setSimulatedAnxietyScore(scores.get("anxiety"));
        simulation.setSimulatedSadnessScore(scores.get("sadness"));
        simulation.setSimulatedAngerScore(scores.get("anger"));
        simulation.setSimulatedHappinessScore(scores.get("happiness"));
        simulation.setSimulatedNeutralScore(scores.get("neutral"));

        simulation.setSimulatedPrimaryEmotion(determinePrimaryEmotion(scores));
        simulation.setReactionType(determineReactionType(scenarioType, scores));

        simulation.setExpectedBehavior(generateExpectedBehavior(scenarioType, simulation.getReactionType()));
        simulation.setPossibleResponses(generatePossibleResponses(scenarioType, simulation.getReactionType()));
        simulation.setKeyConcerns(generateKeyConcerns(scenarioType));
        simulation.setRecommendedApproach(SCENARIO_RECOMMENDATIONS.getOrDefault(scenarioType, "耐心倾听，给予陪伴和支持。"));
        simulation.setThingsToAvoid(generateThingsToAvoid(scenarioType));
        simulation.setEmpathyStatement(generateEmpathyStatement(scenarioType, simulation.getReactionType()));
        simulation.setExplanation(generateExplanation(scenarioType, simulation.getReactionType(), scores));

        simulation.setConfidence(BigDecimal.valueOf(0.65 + new Random().nextDouble() * 0.25));
        simulation.setModelUsed("rule_based_with_history");
        simulation.setIsFavorite(false);

        emotionSimulationMapper.insert(simulation);

        return convertToSimulationResult(simulation);
    }

    @Override
    public List<DigitalTwinDTO.EmotionSimulationResult> getSimulationsForElder(Long elderUserId, Integer limit) {
        List<EmotionSimulation> simulations = emotionSimulationMapper.findByElderUserId(elderUserId);

        return simulations.stream()
                .limit(limit != null ? limit : 20)
                .map(this::convertToSimulationResult)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public void toggleSimulationFavorite(Long simulationId, Long guardianUserId) {
        EmotionSimulation simulation = emotionSimulationMapper.selectById(simulationId);
        if (simulation == null) {
            throw new RuntimeException("模拟记录不存在");
        }

        simulation.setIsFavorite(!Boolean.TRUE.equals(simulation.getIsFavorite()));
        emotionSimulationMapper.updateById(simulation);
    }

    @Override
    public List<DigitalTwinDTO.InsightDTO> getInsightsForElder(Long elderUserId, String type, String urgency, Integer limit) {
        List<InsightGeneration> insights;

        if (type != null) {
            insights = insightGenerationMapper.findByElderAndType(elderUserId, type);
        } else if (urgency != null) {
            insights = insightGenerationMapper.findByElderAndUrgency(elderUserId, urgency);
        } else {
            insights = insightGenerationMapper.findByElderUserId(elderUserId);
        }

        return insights.stream()
                .limit(limit != null ? limit : 50)
                .map(this::convertToInsightDTO)
                .collect(Collectors.toList());
    }

    @Override
    public List<DigitalTwinDTO.InsightDTO> getUnreadInsightsForGuardian(Long guardianUserId) {
        List<InsightGeneration> insights = insightGenerationMapper.findUnreadByGuardianUserId(guardianUserId);
        return insights.stream().map(this::convertToInsightDTO).collect(Collectors.toList());
    }

    @Override
    public Integer countUnreadInsights(Long guardianUserId) {
        return insightGenerationMapper.countUnreadByGuardianUserId(guardianUserId);
    }

    @Override
    @Transactional
    public void markInsightAsRead(Long insightId, Long guardianUserId) {
        InsightGeneration insight = insightGenerationMapper.selectById(insightId);
        if (insight == null) {
            return;
        }

        insight.setIsRead(true);
        insight.setReadAt(LocalDateTime.now());
        insightGenerationMapper.updateById(insight);
    }

    @Override
    @Transactional
    public void markAllInsightsAsRead(Long guardianUserId) {
        List<InsightGeneration> unread = insightGenerationMapper.findUnreadByGuardianUserId(guardianUserId);
        for (InsightGeneration insight : unread) {
            insight.setIsRead(true);
            insight.setReadAt(LocalDateTime.now());
            insightGenerationMapper.updateById(insight);
        }
    }

    @Override
    @Transactional
    public void dismissInsight(Long insightId, Long guardianUserId) {
        InsightGeneration insight = insightGenerationMapper.selectById(insightId);
        if (insight == null) {
            return;
        }

        insight.setIsDismissed(true);
        insight.setDismissedAt(LocalDateTime.now());
        insightGenerationMapper.updateById(insight);
    }

    @Override
    @Transactional
    public void generatePeriodicInsights(LocalDate date) {
        if (date == null) {
            date = LocalDate.now();
        }

        List<Long> activeElders = voiceEmotionRecordMapper.selectList(
                new LambdaQueryWrapper<VoiceEmotionRecord>()
                        .ge(VoiceEmotionRecord::getCreatedAt, date.minusDays(7).atStartOfDay())
                        .eq(VoiceEmotionRecord::getIsDeleted, false)
                        .select(VoiceEmotionRecord::getUserId)
                        .groupBy(VoiceEmotionRecord::getUserId)
        ).stream().map(VoiceEmotionRecord::getUserId).distinct().collect(Collectors.toList());

        for (Long elderUserId : activeElders) {
            try {
                generateDailyInsights(elderUserId, date);
            } catch (Exception e) {
                log.error("生成每日洞察失败: userId={}", elderUserId, e);
            }
        }

        if (date.getDayOfWeek().getValue() == 7) {
            for (Long elderUserId : activeElders) {
                try {
                    generateWeeklyInsights(elderUserId, date);
                } catch (Exception e) {
                    log.error("生成每周洞察失败: userId={}", elderUserId, e);
                }
            }
        }
    }

    @Override
    @Transactional
    public void generateDailyInsights(Long elderUserId, LocalDate date) {
        if (date == null) {
            date = LocalDate.now();
        }

        LocalDate yesterday = date.minusDays(1);

        Map<String, Object> comparison = compareToPreviousPeriod(elderUserId, yesterday, 1);

        String trendDirection = (String) comparison.get("trendDirection");
        if ("improving".equals(trendDirection) || "worsening".equals(trendDirection)) {
            InsightGeneration insight = new InsightGeneration();
            insight.setElderUserId(elderUserId);
            insight.setInsightDate(yesterday);
            insight.setInsightType(InsightGeneration.InsightType.EMOTION_TREND.getCode());
            insight.setUrgency("improving".equals(trendDirection) ?
                    InsightGeneration.Urgency.INFORMATIONAL.getCode() :
                    InsightGeneration.Urgency.MEDIUM.getCode());

            if ("improving".equals(trendDirection)) {
                insight.setTitle("情绪状态改善");
                insight.setSummary("检测到用户情绪状态较前一天有所改善");
                insight.setDetailedInsight("根据情绪数据分析，用户昨日的情绪状态较前一天有所改善，抑郁和焦虑倾向有所降低。");
                insight.setRecommendation("继续保持积极的社交活动和健康的生活方式。");
                insight.setTrendDirection(InsightGeneration.TrendDirection.IMPROVING.getCode());
            } else {
                insight.setTitle("情绪状态需要关注");
                insight.setSummary("检测到用户情绪状态较前一天有所下降");
                insight.setDetailedInsight("根据情绪数据分析，用户昨日的情绪状态较前一天有所下降，抑郁或焦虑倾向有所增加。");
                insight.setRecommendation("建议增加陪伴和沟通，关注用户的情绪变化。");
                insight.setTrendDirection(InsightGeneration.TrendDirection.WORSENING.getCode());
                insight.setUrgency(InsightGeneration.Urgency.MEDIUM.getCode());
            }

            insight.setCategory("情绪分析");
            insight.setPriority(3);
            insight.setInsightSource("daily_analysis");
            insight.setIsRead(false);
            insight.setIsDismissed(false);

            insightGenerationMapper.insert(insight);

            List<FamilyConnection> connections = familyConnectionMapper.findActiveByGuardianUserId(elderUserId);
            for (FamilyConnection connection : connections) {
                if (connection.getGuardianUserId() != null) {
                    InsightGeneration guardianInsight = new InsightGeneration();
                    guardianInsight.setGuardianUserId(connection.getGuardianUserId());
                    guardianInsight.setElderUserId(elderUserId);
                    guardianInsight.setInsightDate(yesterday);
                    guardianInsight.setInsightType(insight.getInsightType());
                    guardianInsight.setTitle(insight.getTitle());
                    guardianInsight.setSummary(insight.getSummary());
                    guardianInsight.setDetailedInsight(insight.getDetailedInsight());
                    guardianInsight.setRecommendation(insight.getRecommendation());
                    guardianInsight.setUrgency(insight.getUrgency());
                    guardianInsight.setCategory(insight.getCategory());
                    guardianInsight.setPriority(insight.getPriority());
                    guardianInsight.setInsightSource(insight.getInsightSource());
                    guardianInsight.setIsRead(false);
                    guardianInsight.setIsDismissed(false);
                    insightGenerationMapper.insert(guardianInsight);
                }
            }

            log.info("已生成每日情绪洞察: userId={}, date={}", elderUserId, yesterday);
        }
    }

    @Override
    @Transactional
    public void generateWeeklyInsights(Long elderUserId, LocalDate weekEndDate) {
        LocalDate weekStartDate = weekEndDate.minusDays(6);

        Map<String, Object> comparison = compareToPreviousPeriod(elderUserId, weekEndDate, 7);

        String trendDirection = (String) comparison.get("trendDirection");

        InsightGeneration insight = new InsightGeneration();
        insight.setElderUserId(elderUserId);
        insight.setInsightDate(weekEndDate);
        insight.setInsightType(InsightGeneration.InsightType.EMOTION_TREND.getCode());

        insight.setTitle("本周情绪趋势分析");

        if ("improving".equals(trendDirection)) {
            insight.setSummary("本周情绪状态整体改善");
            insight.setDetailedInsight("过去一周的情绪数据分析显示，用户的情绪状态较前一周有所改善。抑郁和焦虑倾向呈下降趋势，幸福指数有所上升。");
            insight.setTrendDirection(InsightGeneration.TrendDirection.IMPROVING.getCode());
            insight.setUrgency(InsightGeneration.Urgency.INFORMATIONAL.getCode());
        } else if ("worsening".equals(trendDirection)) {
            insight.setSummary("本周情绪状态需要关注");
            insight.setDetailedInsight("过去一周的情绪数据分析显示，用户的情绪状态较前一周有所下降。抑郁或焦虑倾向呈上升趋势，建议增加关注。");
            insight.setTrendDirection(InsightGeneration.TrendDirection.WORSENING.getCode());
            insight.setUrgency(InsightGeneration.Urgency.HIGH.getCode());
        } else {
            insight.setSummary("本周情绪状态稳定");
            insight.setDetailedInsight("过去一周的情绪数据分析显示，用户的情绪状态保持稳定，与前一周相比没有显著变化。");
            insight.setTrendDirection(InsightGeneration.TrendDirection.STABLE.getCode());
            insight.setUrgency(InsightGeneration.Urgency.INFORMATIONAL.getCode());
        }

        insight.setRecommendation("建议继续保持规律的作息和社交活动，如发现异常及时关注。");
        insight.setCategory("周度分析");
        insight.setPriority(4);
        insight.setInsightSource("weekly_analysis");
        insight.setIsRead(false);
        insight.setIsDismissed(false);

        insightGenerationMapper.insert(insight);

        log.info("已生成每周情绪洞察: userId={}, weekEnd={}", elderUserId, weekEndDate);
    }

    @Override
    public Map<String, Object> compareToPreviousPeriod(Long elderUserId, LocalDate endDate, Integer days) {
        Map<String, Object> result = new LinkedHashMap<>();

        LocalDate currentStart = endDate.minusDays(days - 1);
        LocalDate previousEnd = currentStart.minusDays(1);
        LocalDate previousStart = previousEnd.minusDays(days - 1);

        List<EmotionTrend> currentTrends = emotionTrendMapper.findByUserIdAndDateRange(elderUserId, currentStart, endDate);
        List<EmotionTrend> previousTrends = emotionTrendMapper.findByUserIdAndDateRange(elderUserId, previousStart, previousEnd);

        double currentAvgDepression = calculateAverageDepression(currentTrends);
        double previousAvgDepression = calculateAverageDepression(previousTrends);

        double change = currentAvgDepression - previousAvgDepression;
        double changePercent = previousAvgDepression > 0 ? (change / previousAvgDepression) * 100 : 0;

        result.put("currentPeriod", Map.of("start", currentStart, "end", endDate, "avgDepression", currentAvgDepression));
        result.put("previousPeriod", Map.of("start", previousStart, "end", previousEnd, "avgDepression", previousAvgDepression));
        result.put("absoluteChange", round(change, 4));
        result.put("percentChange", round(changePercent, 2));

        String trendDirection;
        if (change < -0.05) {
            trendDirection = "improving";
        } else if (change > 0.05) {
            trendDirection = "worsening";
        } else {
            trendDirection = "stable";
        }
        result.put("trendDirection", trendDirection);

        return result;
    }

    @Override
    public String generateCommunicationAdvice(Long elderUserId, String situation) {
        Optional<EmotionalProfile> profileOpt = emotionalProfileMapper.findLatestByUserId(elderUserId);

        StringBuilder advice = new StringBuilder();

        if (profileOpt.isPresent()) {
            EmotionalProfile profile = profileOpt.get();

            if (profile.getCommunicationStyle() != null) {
                switch (profile.getCommunicationStyle()) {
                    case "direct":
                        advice.append("用户喜欢直接的表达方式，建议开门见山，避免绕弯子。");
                        break;
                    case "indirect":
                        advice.append("用户偏好间接的表达方式，建议先从轻松话题引入，逐步过渡到主题。");
                        break;
                    case "reserved":
                        advice.append("用户性格偏内向，需要更多的耐心和等待，不要急于打破沉默。");
                        break;
                    case "expressive":
                        advice.append("用户情感外露，善于表达，建议给予积极的回应和互动。");
                        break;
                    default:
                        advice.append("建议保持耐心，尊重用户的沟通节奏。");
                }
            }

            if (profile.getPreferredTopics() != null) {
                advice.append("\n\n推荐的话题：").append(profile.getPreferredTopics());
            }

            if (profile.getAvoidedTopics() != null) {
                advice.append("\n\n避免的话题：").append(profile.getAvoidedTopics());
            }
        } else {
            advice.append("建议从轻松的话题开始，如天气、饮食、健康等。");
            advice.append("\n\n保持耐心，观察用户的反应，适时调整话题和节奏。");
            advice.append("\n\n真诚的赞美和倾听是最有效的沟通方式。");
        }

        if (situation != null && !situation.isEmpty()) {
            advice.append("\n\n针对当前场景（").append(situation).append("）的建议：");

            if (situation.contains("医疗") || situation.contains("就医")) {
                advice.append("\n- 提前了解就诊流程并详细告知");
                advice.append("\n- 陪同就诊，代为记录医生建议");
                advice.append("\n- 准备好既往病史和用药清单");
            } else if (situation.contains("科技") || situation.contains("手机") || situation.contains("电脑")) {
                advice.append("\n- 保持耐心，用简单易懂的语言讲解");
                advice.append("\n- 分步演示，边做边说");
                advice.append("\n- 写下来或录屏方便回顾");
            } else if (situation.contains("聚会") || situation.contains("社交")) {
                advice.append("\n- 提前告知计划，给予充分准备时间");
                advice.append("\n- 保持环境安静舒适");
                advice.append("\n- 尊重老人的节奏，不要强迫社交");
            }
        }

        return advice.toString();
    }

    @Override
    public List<String> getRecommendedTopics(Long elderUserId) {
        Optional<EmotionalProfile> profileOpt = emotionalProfileMapper.findLatestByUserId(elderUserId);

        List<String> topics = new ArrayList<>();

        if (profileOpt.isPresent() && profileOpt.get().getPreferredTopics() != null) {
            String[] preferred = profileOpt.get().getPreferredTopics().split(",");
            topics.addAll(Arrays.asList(preferred));
        }

        if (topics.isEmpty()) {
            topics.add("天气和季节变化");
            topics.add("近期的饮食和健康状况");
            topics.add("年轻时的工作经历");
            topics.add("家庭成员的近况");
            topics.add("喜欢的食物和烹饪");
            topics.add("过去的旅行经历");
            topics.add("喜欢的音乐和歌曲");
            topics.add("电视节目和戏剧");
        }

        return topics;
    }

    @Override
    public List<String> getAvoidedTopics(Long elderUserId) {
        Optional<EmotionalProfile> profileOpt = emotionalProfileMapper.findLatestByUserId(elderUserId);

        List<String> topics = new ArrayList<>();

        if (profileOpt.isPresent() && profileOpt.get().getAvoidedTopics() != null) {
            String[] avoided = profileOpt.get().getAvoidedTopics().split(",");
            topics.addAll(Arrays.asList(avoided));
        }

        if (topics.isEmpty()) {
            topics.add("亲友离世等悲伤话题");
            topics.add("身体状况的负面讨论");
            topics.add("金钱和财务问题");
            topics.add("子女或孙辈的负面消息");
            topics.add("政治和争议性话题");
        }

        return topics;
    }

    @Override
    public DigitalTwinDTO.EmotionalSnapshotDTO buildEmotionalProfileFromHistory(Long elderUserId, Integer days) {
        if (days == null) {
            days = 7;
        }

        LocalDate endDate = LocalDate.now();
        LocalDate startDate = endDate.minusDays(days - 1);

        List<VoiceEmotionRecord> records = voiceEmotionRecordMapper.findByUserIdAndDateRange(
                elderUserId,
                startDate.atStartOfDay(),
                endDate.atTime(23, 59, 59)
        );

        DigitalTwinDTO.EmotionalSnapshotDTO snapshot = new DigitalTwinDTO.EmotionalSnapshotDTO();
        snapshot.setElderUserId(elderUserId);
        snapshot.setSnapshotDate(endDate);
        snapshot.setDaysOfData(records.size());

        if (records.isEmpty()) {
            snapshot.setDominantEmotion("neutral");
            snapshot.setEmotionalPattern(EmotionalProfile.EmotionalPattern.UNCLEAR.getCode());

            DigitalTwinDTO.EmotionScore score = new DigitalTwinDTO.EmotionScore();
            score.setDepression(BigDecimal.ZERO);
            score.setAnxiety(BigDecimal.ZERO);
            score.setSadness(BigDecimal.ZERO);
            score.setAnger(BigDecimal.ZERO);
            score.setHappiness(BigDecimal.ZERO);
            score.setNeutral(BigDecimal.ONE);
            snapshot.setEmotionScores(score);

            snapshot.setRecommendedApproach("建议鼓励用户进行语音交流，以便更好地了解其情绪状态。");
            return snapshot;
        }

        double avgDepression = records.stream()
                .filter(r -> r.getDepressionScore() != null)
                .mapToDouble(r -> r.getDepressionScore().doubleValue())
                .average()
                .orElse(0.0);

        double avgAnxiety = records.stream()
                .filter(r -> r.getAnxietyScore() != null)
                .mapToDouble(r -> r.getAnxietyScore().doubleValue())
                .average()
                .orElse(0.0);

        double avgSadness = records.stream()
                .filter(r -> r.getSadnessScore() != null)
                .mapToDouble(r -> r.getSadnessScore().doubleValue())
                .average()
                .orElse(0.0);

        double avgAnger = records.stream()
                .filter(r -> r.getAngerScore() != null)
                .mapToDouble(r -> r.getAngerScore().doubleValue())
                .average()
                .orElse(0.0);

        double avgHappiness = records.stream()
                .filter(r -> r.getHappinessScore() != null)
                .mapToDouble(r -> r.getHappinessScore().doubleValue())
                .average()
                .orElse(0.0);

        Map<String, Long> emotionCount = records.stream()
                .filter(r -> r.getPrimaryEmotion() != null)
                .collect(Collectors.groupingBy(VoiceEmotionRecord::getPrimaryEmotion, Collectors.counting()));

        String dominantEmotion = emotionCount.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse("neutral");

        List<String> keyIndicators = new ArrayList<>();
        if (avgDepression >= 0.25) {
            keyIndicators.add("存在抑郁倾向");
        }
        if (avgAnxiety >= 0.25) {
            keyIndicators.add("存在焦虑倾向");
        }
        if (avgHappiness >= 0.3) {
            keyIndicators.add("存在积极情绪");
        }

        DigitalTwinDTO.EmotionScore score = new DigitalTwinDTO.EmotionScore();
        score.setDepression(BigDecimal.valueOf(round(avgDepression, 4)));
        score.setAnxiety(BigDecimal.valueOf(round(avgAnxiety, 4)));
        score.setSadness(BigDecimal.valueOf(round(avgSadness, 4)));
        score.setAnger(BigDecimal.valueOf(round(avgAnger, 4)));
        score.setHappiness(BigDecimal.valueOf(round(avgHappiness, 4)));
        score.setNeutral(BigDecimal.valueOf(round(1.0 - avgDepression - avgAnxiety, 4)));

        snapshot.setEmotionScores(score);
        snapshot.setDominantEmotion(dominantEmotion);
        snapshot.setEmotionalPattern(determineEmotionalPattern(records, avgDepression, avgAnxiety, avgHappiness));
        snapshot.setKeyIndicators(keyIndicators);
        snapshot.setRecommendedApproach(generateRecommendedApproach(avgDepression, avgAnxiety, avgHappiness));

        return snapshot;
    }
