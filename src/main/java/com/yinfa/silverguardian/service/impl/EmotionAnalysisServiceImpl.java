package com.yinfa.silverguardian.service.impl;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yinfa.silverguardian.dto.EmotionAnalysisResultDTO;
import com.yinfa.silverguardian.entity.EmotionAnalysis;
import com.yinfa.silverguardian.mapper.EmotionAnalysisMapper;
import com.yinfa.silverguardian.service.EmotionAnalysisService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Slf4j
@Service
public class EmotionAnalysisServiceImpl extends ServiceImpl<EmotionAnalysisMapper, EmotionAnalysis> implements EmotionAnalysisService {

    @Value("${nlp.api.url:}")
    private String nlpApiUrl;

    @Value("${nlp.api.key:}")
    private String nlpApiKey;

    @Value("${voice.api.url:}")
    private String voiceApiUrl;

    @Value("${voice.api.key:}")
    private String voiceApiKey;

    @Value("${emotion.threshold.depression:0.7}")
    private double depressionThreshold;

    @Value("${emotion.threshold.anxiety:0.6}")
    private double anxietyThreshold;

    @Value("${emotion.threshold.loneliness:0.5}")
    private double lonelinessThreshold;

    @Autowired(required = false)
    private com.yinfa.silverguardian.service.CrisisAlertService crisisAlertService;

    private static final Set<String> DEPRESSION_KEYWORDS = new HashSet<>(Arrays.asList(
            "活着没意思", "不想活", "想死", "结束自己", "一了百了",
            "没用", "废物", "累赘", "没人要", "被抛弃",
            "绝望", "无望", "黑暗", "深渊", "痛苦不堪",
            "抑郁", "压抑", "闷闷不乐", "开心不起来", "高兴不起来",
            "孤单", "孤独", "没人陪", "一个人", "冷清"
    ));

    private static final Set<String> ANXIETY_KEYWORDS = new HashSet<>(Arrays.asList(
            "担心", "害怕", "恐惧", "焦虑", "不安",
            "紧张", "心慌", "心跳快", "睡不着", "失眠",
            "忧虑", "发愁", "怕出事", "担心孩子", "担心家人",
            "烦躁", "易怒", "坐立不安", "心神不宁"
    ));

    private static final Set<String> LONELINESS_KEYWORDS = new HashSet<>(Arrays.asList(
            "孤独", "孤单", "寂寞", "冷清", "空荡荡",
            "没人说话", "没人陪伴", "一个人", "孤零零",
            "想念", "思念", "想孩子", "盼着回来",
            "隔壁老王", "老伙伴", "老朋友", "想聊天"
    ));

    private static final Set<String> HAPPINESS_KEYWORDS = new HashSet<>(Arrays.asList(
            "开心", "高兴", "快乐", "幸福", "满足",
            "孩子们回来了", "孙辈", "孙子", "孙女", "外孙",
            "聚会", "热闹", "温馨", "暖心",
            "散步", "锻炼", "下棋", "打牌", "跳广场舞",
            "好吃", "美味", "满意", "感谢"
    ));

    @Override
    @Transactional(rollbackFor = Exception.class)
    public EmotionAnalysisResultDTO analyzeText(Long userId, String text, Integer sourceType, Long sourceId) {
        log.info("开始文本情感分析: userId={}, sourceType={}, sourceId={}", userId, sourceType, sourceId);

        EmotionAnalysisResultDTO result;
        
        // 优先使用外部NLP API，如果配置了的话
        if (StringUtils.hasText(nlpApiUrl) && StringUtils.hasText(nlpApiKey)) {
            result = callExternalNlpApi(text);
        } else {
            // 使用本地规则引擎
            result = analyzeTextInternal(text);
        }

        // 保存分析记录
        saveAnalysisRecord(userId, result, sourceType, sourceId, 1);

        // 检查是否需要触发危机预警
        checkAndTriggerAlert(userId, result, sourceType, sourceId);

        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public EmotionAnalysisResultDTO analyzeVoice(Long userId, String voiceUrl, Integer sourceType, Long sourceId) {
        log.info("开始语音情感分析: userId={}, sourceType={}, sourceId={}", userId, sourceType, sourceId);

        EmotionAnalysisResultDTO result;
        
        if (StringUtils.hasText(voiceApiUrl) && StringUtils.hasText(voiceApiKey)) {
            result = callExternalVoiceApi(voiceUrl);
        } else {
            // 语音分析本地简化版（实际项目中建议集成专业语音API）
            result = analyzeVoiceInternal(voiceUrl);
        }

        // 保存分析记录
        saveAnalysisRecord(userId, result, sourceType, sourceId, 2);

        // 检查是否需要触发危机预警
        checkAndTriggerAlert(userId, result, sourceType, sourceId);

        return result;
    }

    @Override
    public EmotionAnalysisResultDTO analyzeTextInternal(String text) {
        EmotionAnalysisResultDTO result = new EmotionAnalysisResultDTO();
        
        double depressionScore = calculateScore(text, DEPRESSION_KEYWORDS);
        double anxietyScore = calculateScore(text, ANXIETY_KEYWORDS);
        double lonelinessScore = calculateScore(text, LONELINESS_KEYWORDS);
        double happinessScore = calculateScore(text, HAPPINESS_KEYWORDS);

        // 归一化处理
        double total = depressionScore + anxietyScore + lonelinessScore + happinessScore;
        if (total > 0) {
            depressionScore = Math.min(depressionScore / total * 2, 1.0);
            anxietyScore = Math.min(anxietyScore / total * 2, 1.0);
            lonelinessScore = Math.min(lonelinessScore / total * 2, 1.0);
            happinessScore = Math.min(happinessScore / total * 2, 1.0);
        }

        result.setDepressionScore(BigDecimal.valueOf(depressionScore).setScale(4, RoundingMode.HALF_UP));
        result.setAnxietyScore(BigDecimal.valueOf(anxietyScore).setScale(4, RoundingMode.HALF_UP));
        result.setLonelinessScore(BigDecimal.valueOf(lonelinessScore).setScale(4, RoundingMode.HALF_UP));
        result.setHappinessScore(BigDecimal.valueOf(happinessScore).setScale(4, RoundingMode.HALF_UP));

        // 判断主要情感类型
        if (happinessScore > depressionScore && happinessScore > anxietyScore && happinessScore > lonelinessScore) {
            result.setEmotionType("positive");
        } else if (depressionScore > anxietyThreshold || anxietyScore > anxietyThreshold || lonelinessScore > lonelinessThreshold) {
            result.setEmotionType("negative");
        } else {
            result.setEmotionType("neutral");
        }

        // 判断是否需要预警
        boolean needAlert = depressionScore > depressionThreshold || 
                           anxietyScore > anxietyThreshold ||
                           (lonelinessScore > lonelinessThreshold && total > 0.3);
        
        result.setNeedAlert(needAlert);
        
        if (needAlert) {
            StringBuilder message = new StringBuilder("检测到潜在心理问题风险：");
            if (depressionScore > depressionThreshold) {
                message.append("抑郁倾向(得分").append(String.format("%.2f", depressionScore)).append(")，");
            }
            if (anxietyScore > anxietyThreshold) {
                message.append("焦虑倾向(得分").append(String.format("%.2f", anxietyScore)).append(")，");
            }
            if (lonelinessScore > lonelinessThreshold) {
                message.append("孤独倾向(得分").append(String.format("%.2f", lonelinessScore)).append(")，");
            }
            if (message.length() > 0) {
                message.setLength(message.length() - 1);
            }
            result.setAlertMessage(message.toString());
        }

        return result;
    }

    @Override
    public EmotionAnalysisResultDTO analyzeVoiceInternal(String voiceUrl) {
        // 语音分析本地简化版
        // 实际项目中应集成语音识别API，先转文字再做情感分析，或直接使用语音情感分析API
        EmotionAnalysisResultDTO result = new EmotionAnalysisResultDTO();
        
        // 默认返回中性情感
        result.setEmotionType("neutral");
        result.setDepressionScore(BigDecimal.valueOf(0.3));
        result.setAnxietyScore(BigDecimal.valueOf(0.2));
        result.setLonelinessScore(BigDecimal.valueOf(0.25));
        result.setHappinessScore(BigDecimal.valueOf(0.25));
        result.setNeedAlert(false);
        
        log.warn("语音情感分析使用本地简化版，建议集成专业语音API进行准确分析");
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
        
        // 按日期分组统计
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

    private double calculateScore(String text, Set<String> keywords) {
        if (text == null || text.isEmpty()) return 0.0;
        
        String lowerText = text.toLowerCase();
        int matchCount = 0;
        
        for (String keyword : keywords) {
            if (lowerText.contains(keyword)) {
                matchCount++;
                log.debug("匹配到关键词: {}", keyword);
            }
        }
        
        // 基于匹配数量计算得分，最多匹配5个关键词达到较高分数
        return Math.min(matchCount * 0.25, 1.0);
    }

    private EmotionAnalysisResultDTO callExternalNlpApi(String text) {
        try {
            log.info("调用外部NLP API: {}", nlpApiUrl);
            
            JSONObject body = new JSONObject();
            body.put("text", text);
            body.put("api_key", nlpApiKey);
            
            HttpResponse response = HttpRequest.post(nlpApiUrl)
                    .header("Content-Type", "application/json")
                    .body(body.toString())
                    .timeout(30000)
                    .execute();
            
            if (response.isOk()) {
                JSONObject result = JSONUtil.parseObj(response.body());
                return parseNlpApiResponse(result);
            }
        } catch (Exception e) {
            log.error("调用外部NLP API失败，使用本地规则引擎: ", e);
        }
        
        return analyzeTextInternal(text);
    }

    private EmotionAnalysisResultDTO callExternalVoiceApi(String voiceUrl) {
        try {
            log.info("调用外部语音分析API: {}", voiceApiUrl);
            
            JSONObject body = new JSONObject();
            body.put("voice_url", voiceUrl);
            body.put("api_key", voiceApiKey);
            
            HttpResponse response = HttpRequest.post(voiceApiUrl)
                    .header("Content-Type", "application/json")
                    .body(body.toString())
                    .timeout(60000)
                    .execute();
            
            if (response.isOk()) {
                JSONObject result = JSONUtil.parseObj(response.body());
                return parseVoiceApiResponse(result);
            }
        } catch (Exception e) {
            log.error("调用外部语音API失败，使用本地简化分析: ", e);
        }
        
        return analyzeVoiceInternal(voiceUrl);
    }

    private EmotionAnalysisResultDTO parseNlpApiResponse(JSONObject response) {
        EmotionAnalysisResultDTO result = new EmotionAnalysisResultDTO();
        
        // 示例解析，根据实际API返回格式调整
        result.setEmotionType(response.getStr("emotion_type", "neutral"));
        result.setDepressionScore(response.getBigDecimal("depression_score", BigDecimal.ZERO));
        result.setAnxietyScore(response.getBigDecimal("anxiety_score", BigDecimal.ZERO));
        result.setLonelinessScore(response.getBigDecimal("loneliness_score", BigDecimal.ZERO));
        result.setHappinessScore(response.getBigDecimal("happiness_score", BigDecimal.ZERO));
        result.setNeedAlert(response.getBool("need_alert", false));
        result.setAlertMessage(response.getStr("alert_message"));
        
        return result;
    }

    private EmotionAnalysisResultDTO parseVoiceApiResponse(JSONObject response) {
        return parseNlpApiResponse(response);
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
