package com.silverguardian.service.impl;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.silverguardian.client.PythonNlpClientService;
import com.silverguardian.dto.EmotionTrendDTO;
import com.silverguardian.dto.RiskProfileDTO;
import com.silverguardian.dto.VoiceEmotionDTO;
import com.silverguardian.entity.DepressionRiskProfile;
import com.silverguardian.entity.EmotionTrend;
import com.silverguardian.entity.VoiceEmotionRecord;
import com.silverguardian.mapper.DepressionRiskProfileMapper;
import com.silverguardian.mapper.EmotionTrendMapper;
import com.silverguardian.mapper.VoiceEmotionRecordMapper;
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
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class VoiceEmotionAnalysisServiceImpl implements VoiceEmotionAnalysisService {

    private final VoiceEmotionRecordMapper voiceEmotionRecordMapper;
    private final EmotionTrendMapper emotionTrendMapper;
    private final DepressionRiskProfileMapper depressionRiskProfileMapper;
    private final PythonNlpClientService pythonNlpClientService;

    private static final BigDecimal DEPRESSION_THRESHOLD_MILD = new BigDecimal("0.25");
    private static final BigDecimal DEPRESSION_THRESHOLD_MODERATE = new BigDecimal("0.50");
    private static final BigDecimal DEPRESSION_THRESHOLD_SEVERE = new BigDecimal("0.70");

    private static final BigDecimal ANXIETY_THRESHOLD_MILD = new BigDecimal("0.25");
    private static final BigDecimal ANXIETY_THRESHOLD_MODERATE = new BigDecimal("0.50");

    @Override
    public VoiceEmotionDTO analyzeVoice(VoiceEmotionDTO.VoiceAnalysisRequest request) {
        VoiceEmotionDTO result = new VoiceEmotionDTO();

        try {
            JSONObject pythonResult = pythonNlpClientService.analyzeVoice(
                    request.getVoiceUrl(),
                    request.getVoiceData(),
                    "zh",
                    request.getUserDialect()
            );

            if (pythonResult != null) {
                result = convertToDTO(pythonResult);
            } else {
                result = generateFallbackAnalysis();
            }

        } catch (Exception e) {
            log.error("语音分析失败: {}", e.getMessage(), e);
            result = generateFallbackAnalysis();
        }

        return result;
    }

    @Override
    public VoiceEmotionDTO analyzeVoiceFromUrl(Long userId, String voiceUrl, String sourceType, String sourceId) {
        VoiceEmotionDTO.VoiceAnalysisRequest request = new VoiceEmotionDTO.VoiceAnalysisRequest();
        request.setUserId(userId);
        request.setVoiceUrl(voiceUrl);
        request.setSourceType(sourceType);
        request.setSourceId(sourceId);

        VoiceEmotionDTO analysisResult = analyzeVoice(request);

        saveAnalysisResult(userId, analysisResult, sourceType, sourceId);

        return analysisResult;
    }

    @Override
    @Transactional
    public VoiceEmotionRecord saveAnalysisResult(Long userId, VoiceEmotionDTO dto, String sourceType, String sourceId) {
        if (dto == null) {
            return null;
        }

        VoiceEmotionRecord record = new VoiceEmotionRecord();
        record.setUserId(userId);
        record.setSourceType(sourceType);
        record.setSourceId(sourceId);
        record.setDurationSeconds(dto.getDurationSeconds() != null ? dto.getDurationSeconds() : BigDecimal.ZERO);

        if (dto.getEmotionAnalysis() != null) {
            VoiceEmotionDTO.EmotionAnalysis emotion = dto.getEmotionAnalysis();
            record.setPrimaryEmotion(emotion.getPrimaryEmotion());
            record.setDepressionScore(emotion.getDepressionScore());
            record.setAnxietyScore(emotion.getAnxietyScore());
            record.setSadnessScore(emotion.getSadnessScore());
            record.setAngerScore(emotion.getAngerScore());
            record.setHappinessScore(emotion.getHappinessScore());
            record.setNeutralScore(emotion.getNeutralScore());
            record.setConfidence(emotion.getConfidence());

            if (!CollectionUtils.isEmpty(emotion.getIndicators())) {
                record.setIndicators(String.join(",", emotion.getIndicators()));
            }
        }

        if (dto.getAcousticFeatures() != null) {
            VoiceEmotionDTO.AcousticFeatures features = dto.getAcousticFeatures();
            record.setAvgPitchHz(features.getAvgPitchHz());
            record.setPitchVariation(features.getPitchVariation());
            record.setPitchRange(features.getPitchRange());
            record.setVolumeDb(features.getVolumeDb());
            record.setSpeechRate(features.getSpeechRate());
            record.setJitter(features.getJitter());
            record.setShimmer(features.getShimmer());
            record.setPauseRatio(features.getPauseRatio());
            record.setEnergyVariation(features.getEnergyVariation());
            record.setSilentSegments(features.getSilentSegments());
            record.setSpeechSegments(features.getSpeechSegments());
        }

        if (dto.getAlertInfo() != null) {
            record.setNeedAlert(dto.getAlertInfo().getNeedAlert());
            record.setAlertLevel(dto.getAlertInfo().getAlertLevel());
            record.setAlertMessage(dto.getAlertInfo().getAlertMessage());
            record.setAlertSent(dto.getAlertInfo().getAlertSent());
            record.setAlertSentAt(dto.getAlertInfo().getAlertSentAt());
        }

        if (dto.getAlertInfo() == null || dto.getAlertInfo().getNeedAlert() == null) {
            AlertAssessment assessment = assessAlertNeed(record);
            record.setNeedAlert(assessment.needAlert);
            record.setAlertLevel(assessment.alertLevel);
            record.setAlertMessage(assessment.alertMessage);
            record.setAlertSent(false);
        }

        record.setTranscription(dto.getTranscription());
        record.setDetectedDialect(dto.getDetectedDialect());
        record.setIsProcessed(true);
        record.setProcessedAt(LocalDateTime.now());

        voiceEmotionRecordMapper.insert(record);

        log.info("已保存语音情绪分析记录: userId={}, emotion={}, needAlert={}",
                userId, record.getPrimaryEmotion(), record.getNeedAlert());

        if (Boolean.TRUE.equals(record.getNeedAlert())) {
            processAlert(record);
        }

        return record;
    }

    @Override
    public List<VoiceEmotionDTO> getUserRecords(Long userId, Integer limit) {
        LambdaQueryWrapper<VoiceEmotionRecord> wrapper = new LambdaQueryWrapper<VoiceEmotionRecord>()
                .eq(VoiceEmotionRecord::getUserId, userId)
                .eq(VoiceEmotionRecord::getIsDeleted, false)
                .orderByDesc(VoiceEmotionRecord::getCreatedAt)
                .last("LIMIT " + (limit != null ? limit : 20));

        List<VoiceEmotionRecord> records = voiceEmotionRecordMapper.selectList(wrapper);
        return records.stream().map(this::convertRecordToDTO).collect(Collectors.toList());
    }

    @Override
    public List<VoiceEmotionDTO> getUserAlerts(Long userId) {
        List<VoiceEmotionRecord> records = voiceEmotionRecordMapper.findAlertsByUserId(userId);
        return records.stream().map(this::convertRecordToDTO).collect(Collectors.toList());
    }

    @Override
    public List<VoiceEmotionDTO> getUserRecordsByDateRange(Long userId, LocalDate startDate, LocalDate endDate) {
        LocalDateTime start = startDate.atStartOfDay();
        LocalDateTime end = endDate.atTime(LocalTime.MAX);

        List<VoiceEmotionRecord> records = voiceEmotionRecordMapper.findByUserIdAndDateRange(userId, start, end);
        return records.stream().map(this::convertRecordToDTO).collect(Collectors.toList());
    }

    @Override
    public EmotionTrendDTO.TrendChartData getEmotionTrendChart(Long userId, LocalDate startDate, LocalDate endDate) {
        EmotionTrendDTO.TrendChartData chartData = new EmotionTrendDTO.TrendChartData();
        chartData.setLabels(new ArrayList<>());
        chartData.setDepressionSeries(new ArrayList<>());
        chartData.setAnxietySeries(new ArrayList<>());
        chartData.setSadnessSeries(new ArrayList<>());
        chartData.setHappinessSeries(new ArrayList<>());

        List<EmotionTrend> trends = emotionTrendMapper.findByUserIdAndDateRange(userId, startDate, endDate);

        for (EmotionTrend trend : trends) {
            chartData.getLabels().add(trend.getTrendDate().toString());
            chartData.getDepressionSeries().add(trend.getAvgDepressionScore() != null
                    ? trend.getAvgDepressionScore().doubleValue() : 0.0);
            chartData.getAnxietySeries().add(trend.getAvgAnxietyScore() != null
                    ? trend.getAvgAnxietyScore().doubleValue() : 0.0);
            chartData.getSadnessSeries().add(trend.getAvgSadnessScore() != null
                    ? trend.getAvgSadnessScore().doubleValue() : 0.0);
            chartData.getHappinessSeries().add(trend.getAvgHappinessScore() != null
                    ? trend.getAvgHappinessScore().doubleValue() : 0.0);
        }

        return chartData;
    }

    @Override
    public EmotionTrendDTO.TrendChartData getDepressionTrendChart(Long userId, Integer days) {
        LocalDate endDate = LocalDate.now();
        LocalDate startDate = endDate.minusDays(days != null ? days : 30);
        return getEmotionTrendChart(userId, startDate, endDate);
    }

    @Override
    public Map<String, Object> getEmotionStatistics(Long userId, LocalDate startDate, LocalDate endDate) {
        Map<String, Object> stats = new LinkedHashMap<>();

        List<VoiceEmotionDTO> records = getUserRecordsByDateRange(userId, startDate, endDate);

        if (records.isEmpty()) {
            stats.put("totalRecords", 0);
            stats.put("alertCount", 0);
            return stats;
        }

        stats.put("totalRecords", records.size());

        long alertCount = records.stream()
                .filter(r -> r.getAlertInfo() != null && Boolean.TRUE.equals(r.getAlertInfo().getNeedAlert()))
                .count();
        stats.put("alertCount", alertCount);

        double avgDepression = records.stream()
                .filter(r -> r.getEmotionAnalysis() != null && r.getEmotionAnalysis().getDepressionScore() != null)
                .mapToDouble(r -> r.getEmotionAnalysis().getDepressionScore().doubleValue())
                .average()
                .orElse(0.0);
        stats.put("avgDepressionScore", round(avgDepression, 4));

        double avgAnxiety = records.stream()
                .filter(r -> r.getEmotionAnalysis() != null && r.getEmotionAnalysis().getAnxietyScore() != null)
                .mapToDouble(r -> r.getEmotionAnalysis().getAnxietyScore().doubleValue())
                .average()
                .orElse(0.0);
        stats.put("avgAnxietyScore", round(avgAnxiety, 4));

        Map<String, Long> emotionDist = records.stream()
                .filter(r -> r.getEmotionAnalysis() != null && r.getEmotionAnalysis().getPrimaryEmotion() != null)
                .collect(Collectors.groupingBy(
                        r -> r.getEmotionAnalysis().getPrimaryEmotion(),
                        Collectors.counting()
                ));
        stats.put("emotionDistribution", emotionDist);

        String dominantEmotion = emotionDist.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse("neutral");
        stats.put("dominantEmotion", dominantEmotion);

        return stats;
    }

    @Override
    public RiskProfileDTO generateRiskProfile(Long userId) {
        LocalDate endDate = LocalDate.now();
        LocalDate startDate = endDate.minusDays(7);
        return generateRiskProfileForPeriod(userId, startDate, endDate);
    }

    @Override
    public RiskProfileDTO generateRiskProfileForPeriod(Long userId, LocalDate startDate, LocalDate endDate) {
        RiskProfileDTO profile = new RiskProfileDTO();
        profile.setUserId(userId);
        profile.setProfileDate(LocalDate.now());

        LocalDateTime start = startDate.atStartOfDay();
        LocalDateTime end = endDate.atTime(LocalTime.MAX);

        List<VoiceEmotionRecord> records = voiceEmotionRecordMapper.findByUserIdAndDateRange(userId, start, end);

        profile.setDaysMonitored((int) ChronoUnit.DAYS.between(startDate, endDate) + 1);
        profile.setVoiceRecordings(records.size());

        if (!records.isEmpty()) {
            double avgDepression = records.stream()
                    .filter(r -> r.getDepressionScore() != null)
                    .mapToDouble(r -> r.getDepressionScore().doubleValue())
                    .average()
                    .orElse(0.0);
            profile.setAvgDepressionFromVoice(BigDecimal.valueOf(round(avgDepression, 4)));

            double avgAnxiety = records.stream()
                    .filter(r -> r.getAnxietyScore() != null)
                    .mapToDouble(r -> r.getAnxietyScore().doubleValue())
                    .average()
                    .orElse(0.0);
            profile.setAvgAnxietyFromVoice(BigDecimal.valueOf(round(avgAnxiety, 4)));

            long alertCount = records.stream()
                    .filter(r -> Boolean.TRUE.equals(r.getNeedAlert()))
                    .count();
            profile.setAlertCountLast7Days((int) alertCount);

            List<String> indicators = new ArrayList<>();
            if (avgDepression >= DEPRESSION_THRESHOLD_MILD.doubleValue()) {
                indicators.add("抑郁倾向明显");
            }
            if (avgAnxiety >= ANXIETY_THRESHOLD_MILD.doubleValue()) {
                indicators.add("焦虑倾向明显");
            }
            if (alertCount > 2) {
                indicators.add("近期预警次数较多");
            }
            profile.setKeyIndicators(indicators);
        }

        String riskLevel = assessRiskLevel(
                profile.getAvgDepressionFromVoice() != null ? profile.getAvgDepressionFromVoice().doubleValue() : 0.0,
                profile.getAvgAnxietyFromVoice() != null ? profile.getAvgAnxietyFromVoice().doubleValue() : 0.0,
                profile.getAlertCountLast7Days()
        );
        profile.setRiskLevel(riskLevel);

        double overallRisk = calculateOverallRisk(profile);
        profile.setOverallRiskScore(BigDecimal.valueOf(round(overallRisk, 4)));

        profile.setRecommendedAction(generateRecommendation(profile));
        profile.setFollowUpPriority(generateFollowUpPriority(profile));

        return profile;
    }

    @Override
    public String assessRiskLevel(Double depressionScore, Double anxietyScore, Integer alertCount) {
        if (depressionScore == null) depressionScore = 0.0;
        if (anxietyScore == null) anxietyScore = 0.0;
        if (alertCount == null) alertCount = 0;

        if (depressionScore >= DEPRESSION_THRESHOLD_SEVERE.doubleValue()
                || (depressionScore >= DEPRESSION_THRESHOLD_MODERATE.doubleValue() && alertCount > 3)) {
            return "very_high";
        }

        if (depressionScore >= DEPRESSION_THRESHOLD_MODERATE.doubleValue()
                || anxietyScore >= DEPRESSION_THRESHOLD_MODERATE.doubleValue()
                || alertCount > 2) {
            return "high";
        }

        if (depressionScore >= DEPRESSION_THRESHOLD_MILD.doubleValue()
                || anxietyScore >= ANXIETY_THRESHOLD_MILD.doubleValue()
                || alertCount > 0) {
            return "moderate";
        }

        if (depressionScore >= 0.1 || alertCount > 0) {
            return "low";
        }

        return "very_low";
    }

    @Override
    public boolean needsGuardianNotification(RiskProfileDTO profile) {
        if (profile == null) {
            return false;
        }

        String riskLevel = profile.getRiskLevel();
        if ("high".equals(riskLevel) || "very_high".equals(riskLevel)) {
            return true;
        }

        if ("moderate".equals(riskLevel) && profile.getAlertCountLast7Days() != null
                && profile.getAlertCountLast7Days() > 2) {
            return true;
        }

        return false;
    }

    @Override
    @Transactional
    public void sendGuardianAlert(Long userId, RiskProfileDTO profile) {
        log.info("发送监护人预警通知: userId={}, riskLevel={}", userId, profile.getRiskLevel());

        DepressionRiskProfile riskProfile = new DepressionRiskProfile();
        riskProfile.setUserId(userId);
        riskProfile.setProfileDate(LocalDate.now());
        riskProfile.setOverallRiskScore(profile.getOverallRiskScore());
        riskProfile.setRiskLevel(profile.getRiskLevel());
        riskProfile.setAlertCountLast7Days(profile.getAlertCountLast7Days());
        riskProfile.setRecommendedAction(profile.getRecommendedAction());
        riskProfile.setFollowUpPriority(profile.getFollowUpPriority());
        riskProfile.setGuardianNotified(true);
        riskProfile.setGuardianNotifiedAt(LocalDateTime.now());

        depressionRiskProfileMapper.insert(riskProfile);
    }

    @Override
    public void processPendingAlerts() {
        List<Map<String, Object>> unsentAlerts = getUnsentAlerts();

        for (Map<String, Object> alert : unsentAlerts) {
            Long userId = (Long) alert.get("userId");
            Long recordId = (Long) alert.get("recordId");

            VoiceEmotionRecord record = voiceEmotionRecordMapper.selectById(recordId);
            if (record != null && !Boolean.TRUE.equals(record.getAlertSent())) {
                log.info("处理预警: recordId={}, userId={}, level={}",
                        recordId, userId, record.getAlertLevel());

                if ("severe".equals(record.getAlertLevel()) || "critical".equals(record.getAlertLevel())) {
                    RiskProfileDTO profile = generateRiskProfile(userId);
                    if (needsGuardianNotification(profile)) {
                        sendGuardianAlert(userId, profile);
                    }
                }

                record.setAlertSent(true);
                record.setAlertSentAt(LocalDateTime.now());
                voiceEmotionRecordMapper.updateById(record);
            }
        }
    }

    @Override
    @Transactional
    public void processDailyTrendAggregation(LocalDate date) {
        log.info("开始每日情绪趋势聚合: {}", date);

        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.atTime(LocalTime.MAX);

        List<Long> userIds = voiceEmotionRecordMapper.selectList(
                new LambdaQueryWrapper<VoiceEmotionRecord>()
                        .between(VoiceEmotionRecord::getCreatedAt, start, end)
                        .eq(VoiceEmotionRecord::getIsDeleted, false)
                        .select(VoiceEmotionRecord::getUserId)
                        .groupBy(VoiceEmotionRecord::getUserId)
        ).stream().map(VoiceEmotionRecord::getUserId).distinct().collect(Collectors.toList());

        for (Long userId : userIds) {
            aggregateUserDayTrend(userId, date);
        }

        log.info("每日情绪趋势聚合完成，处理用户数: {}", userIds.size());
    }

    @Override
    @Transactional
    public void processWeeklyRiskAssessment(LocalDate weekEndDate) {
        log.info("开始每周风险评估: 结束日期={}", weekEndDate);

        LocalDate weekStartDate = weekEndDate.minusDays(6);

        List<Long> userIds = voiceEmotionRecordMapper.selectList(
                new LambdaQueryWrapper<VoiceEmotionRecord>()
                        .between(VoiceEmotionRecord::getCreatedAt,
                                weekStartDate.atStartOfDay(),
                                weekEndDate.atTime(LocalTime.MAX))
                        .eq(VoiceEmotionRecord::getIsDeleted, false)
                        .select(VoiceEmotionRecord::getUserId)
                        .groupBy(VoiceEmotionRecord::getUserId)
        ).stream().map(VoiceEmotionRecord::getUserId).distinct().collect(Collectors.toList());

        for (Long userId : userIds) {
            try {
                RiskProfileDTO profile = generateRiskProfileForPeriod(userId, weekStartDate, weekEndDate);

                if (needsGuardianNotification(profile)) {
                    sendGuardianAlert(userId, profile);
                }

                DepressionRiskProfile riskProfile = new DepressionRiskProfile();
                riskProfile.setUserId(userId);
                riskProfile.setProfileDate(weekEndDate);
                riskProfile.setOverallRiskScore(profile.getOverallRiskScore());
                riskProfile.setRiskLevel(profile.getRiskLevel());
                riskProfile.setDaysMonitored(7);
                riskProfile.setAlertCountLast7Days(profile.getAlertCountLast7Days());
                riskProfile.setRecommendedAction(profile.getRecommendedAction());
                riskProfile.setFollowUpPriority(profile.getFollowUpPriority());

                depressionRiskProfileMapper.insert(riskProfile);

            } catch (Exception e) {
                log.error("用户风险评估失败: userId={}", userId, e);
            }
        }

        log.info("每周风险评估完成，处理用户数: {}", userIds.size());
    }

    @Override
    public List<Map<String, Object>> getUnsentAlerts() {
        List<VoiceEmotionRecord> records = voiceEmotionRecordMapper.selectList(
                new LambdaQueryWrapper<VoiceEmotionRecord>()
                        .eq(VoiceEmotionRecord::getNeedAlert, true)
                        .eq(VoiceEmotionRecord::getAlertSent, false)
                        .eq(VoiceEmotionRecord::getIsDeleted, false)
                        .orderByAsc(VoiceEmotionRecord::getCreatedAt)
        );

        return records.stream().map(r -> {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("recordId", r.getId());
            map.put("userId", r.getUserId());
            map.put("alertLevel", r.getAlertLevel());
            map.put("alertMessage", r.getAlertMessage());
            map.put("createdAt", r.getCreatedAt());
            return map;
        }).collect(Collectors.toList());
    }

    @Override
    public Integer countRecentAlerts(Long userId, Integer days) {
        LocalDate endDate = LocalDate.now();
        LocalDate startDate = endDate.minusDays(days != null ? days : 7);

        return voiceEmotionRecordMapper.selectCount(
                new LambdaQueryWrapper<VoiceEmotionRecord>()
                        .eq(VoiceEmotionRecord::getUserId, userId)
                        .eq(VoiceEmotionRecord::getNeedAlert, true)
                        .eq(VoiceEmotionRecord::getIsDeleted, false)
                        .between(VoiceEmotionRecord::getCreatedAt,
                                startDate.atStartOfDay(),
                                endDate.atTime(LocalTime.MAX))
        ).intValue();
    }

    @Override
    public Map<String, Integer> getEmotionDistribution(Long userId, LocalDate startDate, LocalDate endDate) {
        List<VoiceEmotionDTO> records = getUserRecordsByDateRange(userId, startDate, endDate);

        return records.stream()
                .filter(r -> r.getEmotionAnalysis() != null && r.getEmotionAnalysis().getPrimaryEmotion() != null)
                .collect(Collectors.groupingBy(
                        r -> r.getEmotionAnalysis().getPrimaryEmotion(),
                        Collectors.summingInt(r -> 1)
                ));
    }

    private VoiceEmotionDTO convertToDTO(JSONObject pythonResult) {
        VoiceEmotionDTO dto = new VoiceEmotionDTO();

        dto.setTranscription(pythonResult.getString("transcription"));
        dto.setDetectedDialect(pythonResult.getString("detected_dialect"));

        if (pythonResult.containsKey("processing_time_ms")) {
            dto.setDurationSeconds(BigDecimal.valueOf(
                    pythonResult.getDoubleValue("processing_time_ms") / 1000.0
            ));
        }

        if (pythonResult.containsKey("voice_features")) {
            JSONObject features = pythonResult.getJSONObject("voice_features");
            VoiceEmotionDTO.AcousticFeatures acoustic = new VoiceEmotionDTO.AcousticFeatures();

            acoustic.setAvgPitchHz(getBigDecimal(features, "avg_pitch_hz"));
            acoustic.setPitchVariation(getBigDecimal(features, "pitch_variation"));
            acoustic.setPitchRange(getBigDecimal(features, "pitch_range"));
            acoustic.setVolumeDb(getBigDecimal(features, "volume_db"));
            acoustic.setSpeechRate(getBigDecimal(features, "speech_rate_zcr"));
            acoustic.setJitter(getBigDecimal(features, "jitter"));
            acoustic.setShimmer(getBigDecimal(features, "shimmer"));
            acoustic.setPauseRatio(getBigDecimal(features, "pause_ratio"));
            acoustic.setEnergyVariation(getBigDecimal(features, "energy_variation"));
            acoustic.setSilentSegments(features.getInteger("silent_segments"));
            acoustic.setSpeechSegments(features.getInteger("speech_segments"));

            dto.setAcousticFeatures(acoustic);
        }

        if (pythonResult.containsKey("acoustic_emotion")) {
            JSONObject emotion = pythonResult.getJSONObject("acoustic_emotion");
            VoiceEmotionDTO.EmotionAnalysis analysis = new VoiceEmotionDTO.EmotionAnalysis();

            analysis.setPrimaryEmotion(emotion.getString("primary_emotion"));
            analysis.setDepressionScore(getBigDecimal(emotion, "depression_score"));
            analysis.setAnxietyScore(getBigDecimal(emotion, "anxiety_score"));
            analysis.setSadnessScore(getBigDecimal(emotion, "sadness_score"));
            analysis.setAngerScore(getBigDecimal(emotion, "anger_score"));
            analysis.setHappinessScore(getBigDecimal(emotion, "happiness_score"));
            analysis.setNeutralScore(getBigDecimal(emotion, "neutral_score"));
            analysis.setConfidence(getBigDecimal(emotion, "confidence"));

            JSONArray indicators = emotion.getJSONArray("indicators");
            if (indicators != null && !indicators.isEmpty()) {
                analysis.setIndicators(indicators.toJavaList(String.class));
            }

            dto.setEmotionAnalysis(analysis);
        }

        if (pythonResult.containsKey("text_sentiment")) {
            JSONObject textEmotion = pythonResult.getJSONObject("text_sentiment");
            if (dto.getEmotionAnalysis() == null) {
                dto.setEmotionAnalysis(new VoiceEmotionDTO.EmotionAnalysis());
            }

            VoiceEmotionDTO.EmotionAnalysis emotion = dto.getEmotionAnalysis();
            if (emotion.getDepressionScore() == null) {
                emotion.setDepressionScore(getBigDecimal(textEmotion, "depression_score"));
            }
            if (emotion.getAnxietyScore() == null) {
                emotion.setAnxietyScore(getBigDecimal(textEmotion, "anxiety_score"));
            }
            if (emotion.getPrimaryEmotion() == null) {
                emotion.setPrimaryEmotion(textEmotion.getString("emotion_type"));
            }
        }

        if (dto.getEmotionAnalysis() != null) {
            AlertAssessment assessment = assessAlertNeedFromAnalysis(dto.getEmotionAnalysis());
            VoiceEmotionDTO.AlertInfo alertInfo = new VoiceEmotionDTO.AlertInfo();
            alertInfo.setNeedAlert(assessment.needAlert);
            alertInfo.setAlertLevel(assessment.alertLevel);
            alertInfo.setAlertMessage(assessment.alertMessage);
            alertInfo.setAlertSent(false);
            dto.setAlertInfo(alertInfo);
        }

        return dto;
    }

    private BigDecimal getBigDecimal(JSONObject json, String key) {
        if (json == null || !json.containsKey(key)) {
            return null;
        }
        Object value = json.get(key);
        if (value == null) {
            return null;
        }
        if (value instanceof Number) {
            return BigDecimal.valueOf(((Number) value).doubleValue());
        }
        try {
            return new BigDecimal(value.toString());
        } catch (Exception e) {
            return null;
        }
    }

    private VoiceEmotionDTO generateFallbackAnalysis() {
        VoiceEmotionDTO dto = new VoiceEmotionDTO();

        VoiceEmotionDTO.EmotionAnalysis emotion = new VoiceEmotionDTO.EmotionAnalysis();
        emotion.setPrimaryEmotion("neutral");
        emotion.setDepressionScore(BigDecimal.ZERO);
        emotion.setAnxietyScore(BigDecimal.ZERO);
        emotion.setSadnessScore(BigDecimal.ZERO);
        emotion.setAngerScore(BigDecimal.ZERO);
        emotion.setHappinessScore(BigDecimal.ZERO);
        emotion.setNeutralScore(BigDecimal.ONE);
        emotion.setConfidence(BigDecimal.valueOf(0.5));
        dto.setEmotionAnalysis(emotion);

        VoiceEmotionDTO.AlertInfo alert = new VoiceEmotionDTO.AlertInfo();
        alert.setNeedAlert(false);
        alert.setAlertLevel("normal");
        dto.setAlertInfo(alert);

        return dto;
    }

    private VoiceEmotionDTO convertRecordToDTO(VoiceEmotionRecord record) {
        VoiceEmotionDTO dto = new VoiceEmotionDTO();
        dto.setId(record.getId());
        dto.setUserId(record.getUserId());
        dto.setSourceType(record.getSourceType());
        dto.setSourceId(record.getSourceId());
        dto.setDurationSeconds(record.getDurationSeconds());
        dto.setTranscription(record.getTranscription());
        dto.setDetectedDialect(record.getDetectedDialect());
        dto.setCreatedAt(record.getCreatedAt());

        VoiceEmotionDTO.AcousticFeatures features = new VoiceEmotionDTO.AcousticFeatures();
        features.setAvgPitchHz(record.getAvgPitchHz());
        features.setPitchVariation(record.getPitchVariation());
        features.setPitchRange(record.getPitchRange());
        features.setVolumeDb(record.getVolumeDb());
        features.setSpeechRate(record.getSpeechRate());
        features.setJitter(record.getJitter());
        features.setShimmer(record.getShimmer());
        features.setPauseRatio(record.getPauseRatio());
        features.setEnergyVariation(record.getEnergyVariation());
        features.setSilentSegments(record.getSilentSegments());
        features.setSpeechSegments(record.getSpeechSegments());
        dto.setAcousticFeatures(features);

        VoiceEmotionDTO.EmotionAnalysis emotion = new VoiceEmotionDTO.EmotionAnalysis();
        emotion.setPrimaryEmotion(record.getPrimaryEmotion());
        emotion.setDepressionScore(record.getDepressionScore());
        emotion.setAnxietyScore(record.getAnxietyScore());
        emotion.setSadnessScore(record.getSadnessScore());
        emotion.setAngerScore(record.getAngerScore());
        emotion.setHappinessScore(record.getHappinessScore());
        emotion.setNeutralScore(record.getNeutralScore());
        emotion.setConfidence(record.getConfidence());

        if (StringUtils.hasText(record.getIndicators())) {
            emotion.setIndicators(Arrays.asList(record.getIndicators().split(",")));
        }
        dto.setEmotionAnalysis(emotion);

        VoiceEmotionDTO.AlertInfo alert = new VoiceEmotionDTO.AlertInfo();
        alert.setNeedAlert(record.getNeedAlert());
        alert.setAlertLevel(record.getAlertLevel());
        alert.setAlertMessage(record.getAlertMessage());
        alert.setAlertSent(record.getAlertSent());
        alert.setAlertSentAt(record.getAlertSentAt());
        dto.setAlertInfo(alert);

        return dto;
    }

    private AlertAssessment assessAlertNeed(VoiceEmotionRecord record) {
        AlertAssessment assessment = new AlertAssessment();
        assessment.needAlert = false;
        assessment.alertLevel = "normal";

        List<String> messages = new ArrayList<>();

        double depression = record.getDepressionScore() != null ? record.getDepressionScore().doubleValue() : 0.0;
        double anxiety = record.getAnxietyScore() != null ? record.getAnxietyScore().doubleValue() : 0.0;

        if (depression >= DEPRESSION_THRESHOLD_SEVERE.doubleValue()) {
            assessment.needAlert = true;
            assessment.alertLevel = "critical";
            messages.add("抑郁倾向严重（分数: " + round(depression, 2) + "）");
        } else if (depression >= DEPRESSION_THRESHOLD_MODERATE.doubleValue()) {
            assessment.needAlert = true;
            assessment.alertLevel = "severe";
            messages.add("抑郁倾向明显（分数: " + round(depression, 2) + "）");
        } else if (depression >= DEPRESSION_THRESHOLD_MILD.doubleValue()) {
            assessment.needAlert = true;
            assessment.alertLevel = "moderate";
            messages.add("存在轻度抑郁倾向（分数: " + round(depression, 2) + "）");
        }

        if (anxiety >= ANXIETY_THRESHOLD_MODERATE.doubleValue()) {
            assessment.needAlert = true;
            if ("critical".equals(assessment.alertLevel) || "severe".equals(assessment.alertLevel)) {
                assessment.alertLevel = "severe";
            } else {
                assessment.alertLevel = "moderate";
            }
            messages.add("焦虑倾向明显（分数: " + round(anxiety, 2) + "）");
        }

        if (StringUtils.hasText(record.getIndicators())) {
            String[] indicators = record.getIndicators().split(",");
            if (indicators.length >= 3) {
                assessment.needAlert = true;
                if ("normal".equals(assessment.alertLevel)) {
                    assessment.alertLevel = "mild";
                }
                messages.add("多个情绪预警指标");
            }
        }

        if ("depression".equals(record.getPrimaryEmotion())) {
            assessment.needAlert = true;
            if ("normal".equals(assessment.alertLevel)) {
                assessment.alertLevel = "mild";
            }
            messages.add("主要情绪为抑郁");
        } else if ("sadness".equals(record.getPrimaryEmotion())) {
            if ("normal".equals(assessment.alertLevel)) {
                assessment.alertLevel = "mild";
                assessment.needAlert = true;
            }
            messages.add("主要情绪为悲伤");
        } else if ("anxiety".equals(record.getPrimaryEmotion())) {
            if ("normal".equals(assessment.alertLevel)) {
                assessment.alertLevel = "mild";
                assessment.needAlert = true;
            }
            messages.add("主要情绪为焦虑");
        }

        assessment.alertMessage = String.join("；", messages);
        if (!assessment.needAlert) {
            assessment.alertMessage = "情绪状态正常";
        }

        return assessment;
    }

    private AlertAssessment assessAlertNeedFromAnalysis(VoiceEmotionDTO.EmotionAnalysis emotion) {
        AlertAssessment assessment = new AlertAssessment();
        assessment.needAlert = false;
        assessment.alertLevel = "normal";

        List<String> messages = new ArrayList<>();

        double depression = emotion.getDepressionScore() != null ? emotion.getDepressionScore().doubleValue() : 0.0;
        double anxiety = emotion.getAnxietyScore() != null ? emotion.getAnxietyScore().doubleValue() : 0.0;

        if (depression >= DEPRESSION_THRESHOLD_SEVERE.doubleValue()) {
            assessment.needAlert = true;
            assessment.alertLevel = "critical";
            messages.add("抑郁倾向严重（分数: " + round(depression, 2) + "）");
        } else if (depression >= DEPRESSION_THRESHOLD_MODERATE.doubleValue()) {
            assessment.needAlert = true;
            assessment.alertLevel = "severe";
            messages.add("抑郁倾向明显（分数: " + round(depression, 2) + "）");
        } else if (depression >= DEPRESSION_THRESHOLD_MILD.doubleValue()) {
            assessment.needAlert = true;
            assessment.alertLevel = "moderate";
            messages.add("存在轻度抑郁倾向（分数: " + round(depression, 2) + "）");
        }

        if (anxiety >= ANXIETY_THRESHOLD_MODERATE.doubleValue()) {
            assessment.needAlert = true;
            if ("critical".equals(assessment.alertLevel) || "severe".equals(assessment.alertLevel)) {
                assessment.alertLevel = "severe";
            } else {
                assessment.alertLevel = "moderate";
            }
            messages.add("焦虑倾向明显（分数: " + round(anxiety, 2) + "）");
        }

        if (!CollectionUtils.isEmpty(emotion.getIndicators())) {
            if (emotion.getIndicators().size() >= 3) {
                assessment.needAlert = true;
                if ("normal".equals(assessment.alertLevel)) {
                    assessment.alertLevel = "mild";
                }
                messages.add("多个情绪预警指标: " + String.join(", ", emotion.getIndicators()));
            }
        }

        if ("depression".equals(emotion.getPrimaryEmotion())) {
            assessment.needAlert = true;
            if ("normal".equals(assessment.alertLevel)) {
                assessment.alertLevel = "mild";
            }
            messages.add("主要情绪为抑郁");
        }

        assessment.alertMessage = String.join("；", messages);
        if (!assessment.needAlert) {
            assessment.alertMessage = "情绪状态正常";
        }

        return assessment;
    }

    private void processAlert(VoiceEmotionRecord record) {
        log.info("检测到情绪预警: userId={}, level={}, message={}",
                record.getUserId(), record.getAlertLevel(), record.getAlertMessage());

        if ("severe".equals(record.getAlertLevel()) || "critical".equals(record.getAlertLevel())) {
            RiskProfileDTO profile = generateRiskProfile(record.getUserId());
            if (needsGuardianNotification(profile)) {
                sendGuardianAlert(record.getUserId(), profile);
            }
        }
    }

    private void aggregateUserDayTrend(Long userId, LocalDate date) {
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.atTime(LocalTime.MAX);

        List<VoiceEmotionRecord> records = voiceEmotionRecordMapper.findByUserIdAndDateRange(userId, start, end);

        if (records.isEmpty()) {
            return;
        }

        EmotionTrend trend = new EmotionTrend();
        trend.setUserId(userId);
        trend.setTrendDate(date);
        trend.setRecordCount(records.size());

        double avgDepression = records.stream()
                .filter(r -> r.getDepressionScore() != null)
                .mapToDouble(r -> r.getDepressionScore().doubleValue())
                .average()
                .orElse(0.0);
        trend.setAvgDepressionScore(BigDecimal.valueOf(round(avgDepression, 4)));

        double avgAnxiety = records.stream()
                .filter(r -> r.getAnxietyScore() != null)
                .mapToDouble(r -> r.getAnxietyScore().doubleValue())
                .average()
                .orElse(0.0);
        trend.setAvgAnxietyScore(BigDecimal.valueOf(round(avgAnxiety, 4)));

        double avgSadness = records.stream()
                .filter(r -> r.getSadnessScore() != null)
                .mapToDouble(r -> r.getSadnessScore().doubleValue())
                .average()
                .orElse(0.0);
        trend.setAvgSadnessScore(BigDecimal.valueOf(round(avgSadness, 4)));

        double avgHappiness = records.stream()
                .filter(r -> r.getHappinessScore() != null)
                .mapToDouble(r -> r.getHappinessScore().doubleValue())
                .average()
                .orElse(0.0);
        trend.setAvgHappinessScore(BigDecimal.valueOf(round(avgHappiness, 4)));

        Map<String, Long> emotionDist = records.stream()
                .filter(r -> r.getPrimaryEmotion() != null)
                .collect(Collectors.groupingBy(VoiceEmotionRecord::getPrimaryEmotion, Collectors.counting()));

        String dominantEmotion = emotionDist.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse("neutral");
        trend.setDominantEmotion(dominantEmotion);

        long alertCount = records.stream()
                .filter(r -> Boolean.TRUE.equals(r.getNeedAlert()))
                .count();
        trend.setAlertCount((int) alertCount);

        if (alertCount > 0) {
            trend.setNeedsFollowUp(true);
            trend.setFollowUpSuggestion("建议关注用户情绪状态");
        }

        emotionTrendMapper.insert(trend);
    }

    private double calculateOverallRisk(RiskProfileDTO profile) {
        double score = 0.0;

        if (profile.getAvgDepressionFromVoice() != null) {
            score += profile.getAvgDepressionFromVoice().doubleValue() * 0.5;
        }

        if (profile.getAvgAnxietyFromVoice() != null) {
            score += profile.getAvgAnxietyFromVoice().doubleValue() * 0.3;
        }

        if (profile.getAlertCountLast7Days() != null) {
            score += Math.min(profile.getAlertCountLast7Days() * 0.1, 0.3);
        }

        if (!CollectionUtils.isEmpty(profile.getKeyIndicators())) {
            score += Math.min(profile.getKeyIndicators().size() * 0.05, 0.2);
        }

        return Math.min(score, 1.0);
    }

    private String generateRecommendation(RiskProfileDTO profile) {
        String riskLevel = profile.getRiskLevel();

        if ("very_high".equals(riskLevel)) {
            return "立即联系专业心理医生进行评估，建议监护人密切关注，必要时陪同就医。";
        } else if ("high".equals(riskLevel)) {
            return "建议安排专业心理咨询，监护人增加陪伴和沟通频率，关注情绪变化。";
        } else if ("moderate".equals(riskLevel)) {
            return "建议增加社交活动，鼓励参与社区活动，家人多关心陪伴。";
        } else if ("low".equals(riskLevel)) {
            return "建议保持规律作息，适度运动，保持积极的社交联系。";
        } else {
            return "情绪状态良好，建议继续保持健康的生活方式和社交活动。";
        }
    }

    private String generateFollowUpPriority(RiskProfileDTO profile) {
        String riskLevel = profile.getRiskLevel();

        if ("very_high".equals(riskLevel)) {
            return "immediate";
        } else if ("high".equals(riskLevel)) {
            return "high";
        } else if ("moderate".equals(riskLevel)) {
            return "medium";
        } else if ("low".equals(riskLevel)) {
            return "low";
        } else {
            return "routine";
        }
    }

    private double round(double value, int places) {
        if (places < 0) throw new IllegalArgumentException();

        BigDecimal bd = BigDecimal.valueOf(value);
        bd = bd.setScale(places, RoundingMode.HALF_UP);
        return bd.doubleValue();
    }

    private static class AlertAssessment {
        boolean needAlert;
        String alertLevel;
        String alertMessage;
    }
}
