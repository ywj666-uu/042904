package com.yinfa.silverguardian.service.impl;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yinfa.silverguardian.config.EmotionThresholdProperties;
import com.yinfa.silverguardian.dto.EmotionAnalysisResultDTO;
import com.yinfa.silverguardian.entity.EmotionAnalysis;
import com.yinfa.silverguardian.mapper.EmotionAnalysisMapper;
import com.yinfa.silverguardian.service.EmotionAnalysisService;
import com.yinfa.silverguardian.service.EmotionCacheService;
import com.yinfa.silverguardian.service.PythonNlpClientService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Slf4j
@Service
public class EmotionAnalysisServiceImpl extends ServiceImpl<EmotionAnalysisMapper, EmotionAnalysis> implements EmotionAnalysisService {

    @Resource
    private EmotionThresholdProperties properties;

    @Resource
    private EmotionCacheService cacheService;

    @Resource
    private PythonNlpClientService pythonNlpClientService;

    @Resource(required = false)
    private com.yinfa.silverguardian.service.CrisisAlertService crisisAlertService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public EmotionAnalysisResultDTO analyzeText(Long userId, String text, Integer sourceType, Long sourceId) {
        log.info("开始文本情感分析: userId={}, sourceType={}, sourceId={}", userId, sourceType, sourceId);

        EmotionAnalysisResultDTO result;

        EmotionAnalysisResultDTO cached = cacheService.getFromCache(text);
        if (cached != null) {
            log.debug("命中缓存，直接返回结果");
            result = cached;
        } else {
            try {
                EmotionAnalysisResultDTO pythonResult = pythonNlpClientService.analyzeText(text);
                
                if (pythonResult != null && isResultValid(pythonResult)) {
                    log.debug("使用Python NLP服务分析结果");
                    result = pythonResult;
                } else {
                    log.debug("Python服务不可用或结果无效，使用本地关键词分析");
                    result = analyzeTextInternal(text);
                }
            } catch (Exception e) {
                log.error("情感分析异常，回退到关键词分析: ", e);
                result = analyzeTextInternal(text);
            }

            cacheService.saveToCache(text, result);
        }

        saveAnalysisRecord(userId, result, sourceType, sourceId, 1);

        checkAndTriggerAlert(userId, result, sourceType, sourceId);

        return result;
    }

    private boolean isResultValid(EmotionAnalysisResultDTO result) {
        if (result == null) return false;
        if (result.getEmotionType() == null) return false;
        
        BigDecimal total = BigDecimal.ZERO;
        if (result.getDepressionScore() != null) total = total.add(result.getDepressionScore());
        if (result.getAnxietyScore() != null) total = total.add(result.getAnxietyScore());
        if (result.getLonelinessScore() != null) total = total.add(result.getLonelinessScore());
        if (result.getHappinessScore() != null) total = total.add(result.getHappinessScore());
        
        return total.compareTo(BigDecimal.ZERO) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public EmotionAnalysisResultDTO analyzeVoice(Long userId, String voiceUrl, Integer sourceType, Long sourceId) {
        log.info("开始语音情感分析: userId={}, sourceType={}, sourceId={}", userId, sourceType, sourceId);

        EmotionAnalysisResultDTO result;

        String serviceUrl = properties.getNlpService().getPythonServiceUrl();
        if (StringUtils.hasText(serviceUrl)) {
            result = callPythonVoiceService(voiceUrl);
        } else {
            result = analyzeVoiceInternal(voiceUrl);
        }

        saveAnalysisRecord(userId, result, sourceType, sourceId, 2);

        checkAndTriggerAlert(userId, result, sourceType, sourceId);

        return result;
    }

    private EmotionAnalysisResultDTO callPythonVoiceService(String voiceUrl) {
        String serviceUrl = properties.getNlpService().getPythonServiceUrl();
        int timeout = properties.getNlpService().getTimeout();
        String endpoint = serviceUrl + "/voice/analyze";

        try {
            log.info("调用Python语音分析服务: {}", endpoint);

            Map<String, Object> form = new HashMap<>();
            if (voiceUrl != null) {
                form.put("voice_url", voiceUrl);
            }
            form.put("language", "zh");

            HttpResponse response = HttpRequest.post(endpoint)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .form(form)
                    .timeout(timeout)
                    .execute();

            if (response.isOk()) {
                JSONObject json = JSONUtil.parseObj(response.body());
                return parseVoiceResponse(json);
            } else {
                log.error("Python语音服务返回错误: status={}", response.getStatus());
                return analyzeVoiceInternal(voiceUrl);
            }

        } catch (Exception e) {
            log.error("调用Python语音服务失败: {}", e.getMessage());
            return analyzeVoiceInternal(voiceUrl);
        }
    }

    private EmotionAnalysisResultDTO parseVoiceResponse(JSONObject json) {
        JSONObject textSentiment = json.getJSONObject("text_sentiment");
        if (textSentiment != null) {
            EmotionAnalysisResultDTO result = new EmotionAnalysisResultDTO();
            result.setEmotionType(textSentiment.getStr("emotion_type", "neutral"));
            result.setDepressionScore(parseBigDecimal(textSentiment, "depression_score"));
            result.setAnxietyScore(parseBigDecimal(textSentiment, "anxiety_score"));
            result.setLonelinessScore(parseBigDecimal(textSentiment, "loneliness_score"));
            result.setHappinessScore(parseBigDecimal(textSentiment, "happiness_score"));
            result.setConfidence(parseBigDecimal(textSentiment, "confidence"));
            result.setNeedAlert(textSentiment.getBool("need_alert", false));
            result.setAlertMessage(textSentiment.getStr("alert_message"));
            return result;
        }
        return analyzeVoiceInternal(null);
    }

    private BigDecimal parseBigDecimal(JSONObject json, String key) {
        Object value = json.get(key);
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof BigDecimal) {
            return (BigDecimal) value;
        }
        if (value instanceof Number) {
            return BigDecimal.valueOf(((Number) value).doubleValue())
                    .setScale(4, RoundingMode.HALF_UP);
        }
        try {
            return new BigDecimal(value.toString())
                    .setScale(4, RoundingMode.HALF_UP);
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    @Override
    public EmotionAnalysisResultDTO analyzeTextInternal(String text) {
        EmotionAnalysisResultDTO result = new EmotionAnalysisResultDTO();

        List<String> depressionKeywords = properties.getKeywords().getDepression();
        List<String> anxietyKeywords = properties.getKeywords().getAnxiety();
        List<String> lonelinessKeywords = properties.getKeywords().getLoneliness();
        List<String> happinessKeywords = properties.getKeywords().getHappiness();
        List<String> negationKeywords = properties.getKeywords().getNegation();

        if (depressionKeywords == null) depressionKeywords = Collections.emptyList();
        if (anxietyKeywords == null) anxietyKeywords = Collections.emptyList();
        if (lonelinessKeywords == null) lonelinessKeywords = Collections.emptyList();
        if (happinessKeywords == null) happinessKeywords = Collections.emptyList();
        if (negationKeywords == null) negationKeywords = Collections.emptyList();

        Set<String> negationSet = new HashSet<>(negationKeywords);

        double depressionScore = calculateScoreWithNegation(text, depressionKeywords, negationSet);
        double anxietyScore = calculateScoreWithNegation(text, anxietyKeywords, negationSet);
        double lonelinessScore = calculateScoreWithNegation(text, lonelinessKeywords, negationSet);
        double happinessScore = calculateScore(text, happinessKeywords);

        double total = depressionScore + anxietyScore + lonelinessScore + happinessScore;
        if (total > 0) {
            depressionScore = Math.min(depressionScore / total * 1.5, 1.0);
            anxietyScore = Math.min(anxietyScore / total * 1.5, 1.0);
            lonelinessScore = Math.min(lonelinessScore / total * 1.5, 1.0);
            happinessScore = Math.min(happinessScore / total * 1.5, 1.0);
        }

        result.setDepressionScore(BigDecimal.valueOf(depressionScore).setScale(4, RoundingMode.HALF_UP));
        result.setAnxietyScore(BigDecimal.valueOf(anxietyScore).setScale(4, RoundingMode.HALF_UP));
        result.setLonelinessScore(BigDecimal.valueOf(lonelinessScore).setScale(4, RoundingMode.HALF_UP));
        result.setHappinessScore(BigDecimal.valueOf(happinessScore).setScale(4, RoundingMode.HALF_UP));

        if (happinessScore > depressionScore && happinessScore > anxietyScore && happinessScore > lonelinessScore) {
            result.setEmotionType("positive");
        } else if (depressionScore > properties.getThreshold().getDepression() 
                || anxietyScore > properties.getThreshold().getAnxiety() 
                || lonelinessScore > properties.getThreshold().getLoneliness()) {
            result.setEmotionType("negative");
        } else {
            result.setEmotionType("neutral");
        }

        boolean needAlert = depressionScore > properties.getThreshold().getDepression()
                || anxietyScore > properties.getThreshold().getAnxiety()
                || (lonelinessScore > properties.getThreshold().getLoneliness() && total > 0.3);

        result.setNeedAlert(needAlert);
        result.setConfidence(BigDecimal.valueOf(0.6 + total * 0.25));

        if (needAlert) {
            result.setAlertMessage(buildAlertMessage(depressionScore, anxietyScore, lonelinessScore));
        }

        return result;
    }

    private double calculateScoreWithNegation(String text, List<String> keywords, Set<String> negationKeywords) {
        if (text == null || text.isEmpty() || keywords == null || keywords.isEmpty()) return 0.0;

        String lowerText = text.toLowerCase();
        int matchCount = 0;
        int negatedCount = 0;

        for (String keyword : keywords) {
            if (lowerText.contains(keyword)) {
                boolean isNegated = checkNegation(lowerText, keyword, negationKeywords);
                if (isNegated) {
                    negatedCount++;
                    log.debug("关键词 {} 被否定词修饰", keyword);
                } else {
                    matchCount++;
                    log.debug("匹配到关键词: {}", keyword);
                }
            }
        }

        double score = matchCount * 0.25 - negatedCount * 0.1;
        return Math.max(Math.min(score, 1.0), 0.0);
    }

    private boolean checkNegation(String text, String keyword, Set<String> negationKeywords) {
        int keywordPos = text.indexOf(keyword);
        if (keywordPos == -1) return false;

        int maxDistance = 10;
        String beforeKeyword = text.substring(Math.max(0, keywordPos - maxDistance), keywordPos);

        for (String negation : negationKeywords) {
            if (beforeKeyword.contains(negation)) {
                return true;
            }
        }
        return false;
    }

    private double calculateScore(String text, List<String> keywords) {
        if (text == null || text.isEmpty() || keywords == null || keywords.isEmpty()) return 0.0;

        String lowerText = text.toLowerCase();
        int matchCount = 0;

        for (String keyword : keywords) {
            if (lowerText.contains(keyword)) {
                matchCount++;
            }
        }

        return Math.min(matchCount * 0.25, 1.0);
    }

    private String buildAlertMessage(double depression, double anxiety, double loneliness) {
        StringBuilder message = new StringBuilder("检测到潜在心理问题风险：");
        boolean hasAlert = false;

        if (depression > properties.getThreshold().getDepression()) {
            message.append(String.format("抑郁倾向(得分%.2f)、", depression));
            hasAlert = true;
        }
        if (anxiety > properties.getThreshold().getAnxiety()) {
            message.append(String.format("焦虑倾向(得分%.2f)、", anxiety));
            hasAlert = true;
        }
        if (loneliness > properties.getThreshold().getLoneliness()) {
            message.append(String.format("孤独倾向(得分%.2f)、", loneliness));
            hasAlert = true;
        }

        if (hasAlert && message.length() > 0) {
            message.setLength(message.length() - 1);
            return message.toString();
        }
        return null;
    }

    @Override
    public EmotionAnalysisResultDTO analyzeVoiceInternal(String voiceUrl) {
        EmotionAnalysisResultDTO result = new EmotionAnalysisResultDTO();

        result.setEmotionType("neutral");
        result.setDepressionScore(BigDecimal.valueOf(0.3));
        result.setAnxietyScore(BigDecimal.valueOf(0.2));
        result.setLonelinessScore(BigDecimal.valueOf(0.25));
        result.setHappinessScore(BigDecimal.valueOf(0.25));
        result.setConfidence(BigDecimal.valueOf(0.5));
        result.setNeedAlert(false);

        log.warn("语音情感分析使用本地简化版，建议启动Python NLP微服务进行准确分析");
        return result;
    }

    @Override
    public Page<EmotionAnalysis> getUserAnalysisHistory(Long userId, Integer pageNum, Integer pageSize) {
        Page<EmotionAnalysis> page = new Page<>(pageNum, pageSize);

        LambdaQueryWrapper<EmotionAnalysis> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(EmotionAnalysis::getUserId, userId)
                .orderByDesc(EmotionAnalysis::getCreateTime);

        return this.page(page, wrapper);
    }

    @Override
    public Map<String, Object> getUserEmotionTrend(Long userId, LocalDate startDate, LocalDate endDate) {
        Map<String, Object> result = new LinkedHashMap<>();

        LambdaQueryWrapper<EmotionAnalysis> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(EmotionAnalysis::getUserId, userId)
                .ge(EmotionAnalysis::getCreateTime, startDate.atStartOfDay())
                .le(EmotionAnalysis::getCreateTime, endDate.plusDays(1).atStartOfDay())
                .orderByAsc(EmotionAnalysis::getCreateTime);

        List<EmotionAnalysis> analyses = this.list(wrapper);

        Map<LocalDate, List<EmotionAnalysis>> dailyMap = new LinkedHashMap<>();
        for (EmotionAnalysis analysis : analyses) {
            LocalDate date = analysis.getCreateTime().toLocalDate();
            dailyMap.computeIfAbsent(date, k -> new ArrayList<>()).add(analysis);
        }

        List<Map<String, Object>> trendData = new ArrayList<>();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");

        for (Map.Entry<LocalDate, List<EmotionAnalysis>> entry : dailyMap.entrySet()) {
            Map<String, Object> dailyData = new HashMap<>();
            dailyData.put("date", entry.getKey().format(formatter));

            List<EmotionAnalysis> dayList = entry.getValue();
            double avgDepression = dayList.stream().mapToDouble(a -> a.getDepressionScore() != null ? a.getDepressionScore().doubleValue() : 0).average().orElse(0);
            double avgAnxiety = dayList.stream().mapToDouble(a -> a.getAnxietyScore() != null ? a.getAnxietyScore().doubleValue() : 0).average().orElse(0);
            double avgLoneliness = dayList.stream().mapToDouble(a -> a.getLonelinessScore() != null ? a.getLonelinessScore().doubleValue() : 0).average().orElse(0);
            double avgHappiness = dayList.stream().mapToDouble(a -> a.getHappinessScore() != null ? a.getHappinessScore().doubleValue() : 0).average().orElse(0);

            dailyData.put("avgDepression", BigDecimal.valueOf(avgDepression).setScale(4, RoundingMode.HALF_UP));
            dailyData.put("avgAnxiety", BigDecimal.valueOf(avgAnxiety).setScale(4, RoundingMode.HALF_UP));
            dailyData.put("avgLoneliness", BigDecimal.valueOf(avgLoneliness).setScale(4, RoundingMode.HALF_UP));
            dailyData.put("avgHappiness", BigDecimal.valueOf(avgHappiness).setScale(4, RoundingMode.HALF_UP));
            dailyData.put("count", dayList.size());

            trendData.add(dailyData);
        }

        result.put("trendData", trendData);
        result.put("totalCount", analyses.size());

        return result;
    }

    @Override
    public List<EmotionAnalysis> getRecentAnalysis(Long userId, int limit) {
        LambdaQueryWrapper<EmotionAnalysis> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(EmotionAnalysis::getUserId, userId)
                .orderByDesc(EmotionAnalysis::getCreateTime)
                .last("LIMIT " + limit);
        return this.list(wrapper);
    }

    private void saveAnalysisRecord(Long userId, EmotionAnalysisResultDTO result,
                                     Integer sourceType, Long sourceId, Integer contentType) {
        EmotionAnalysis analysis = new EmotionAnalysis();
        analysis.setUserId(userId);
        analysis.setSourceType(sourceType);
        analysis.setSourceId(sourceId);
        analysis.setContentType(contentType);
        analysis.setEmotionType(result.getEmotionType());
        analysis.setDepressionScore(result.getDepressionScore());
        analysis.setAnxietyScore(result.getAnxietyScore());
        analysis.setLonelinessScore(result.getLonelinessScore());
        analysis.setHappinessScore(result.getHappinessScore());
        analysis.setRawResponse(JSONUtil.toJsonStr(result));
        analysis.setCreateTime(LocalDateTime.now());

        this.save(analysis);
        log.info("情感分析记录已保存: userId={}, emotionType={}", userId, result.getEmotionType());
    }

    @Async
    public void checkAndTriggerAlert(Long userId, EmotionAnalysisResultDTO result,
                                      Integer sourceType, Long sourceId) {
        if (!result.getNeedAlert()) {
            return;
        }

        if (crisisAlertService != null) {
            try {
                crisisAlertService.createAlertIfNeeded(userId, result, sourceType, sourceId);
            } catch (Exception e) {
                log.error("创建危机预警失败: ", e);
            }
        }
    }
}
