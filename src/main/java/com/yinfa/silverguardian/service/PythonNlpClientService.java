package com.yinfa.silverguardian.service;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.yinfa.silverguardian.config.EmotionThresholdProperties;
import com.yinfa.silverguardian.dto.EmotionAnalysisResultDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
public class PythonNlpClientService {

    @Resource
    private EmotionThresholdProperties properties;

    @Resource
    private EmotionCacheService cacheService;

    public enum AnalysisMode {
        KEYWORD_ONLY,
        PYTHON_ONLY,
        HYBRID
    }

    public EmotionAnalysisResultDTO analyzeText(String text) {
        return analyzeText(text, getAnalysisMode());
    }

    public EmotionAnalysisResultDTO analyzeText(String text, AnalysisMode mode) {
        if (text == null || text.trim().isEmpty()) {
            return createNeutralResult();
        }

        EmotionAnalysisResultDTO cached = cacheService.getFromCache(text);
        if (cached != null) {
            log.debug("命中缓存，直接返回结果");
            return cached;
        }

        EmotionAnalysisResultDTO result;

        switch (mode) {
            case PYTHON_ONLY:
                result = analyzeWithPythonService(text);
                if (result == null && properties.getNlpService().isFallbackToKeyword()) {
                    log.warn("Python服务不可用，回退到关键词分析");
                    result = null;
                }
                break;

            case HYBRID:
                result = analyzeWithHybrid(text);
                break;

            case KEYWORD_ONLY:
            default:
                result = null;
                break;
        }

        if (result == null) {
            result = createNeutralResult();
        }

        cacheService.saveToCache(text, result);
        return result;
    }

    private EmotionAnalysisResultDTO analyzeWithPythonService(String text) {
        String serviceUrl = properties.getNlpService().getPythonServiceUrl();
        if (serviceUrl == null || serviceUrl.isEmpty()) {
            log.warn("Python NLP服务URL未配置");
            return null;
        }

        int timeout = properties.getNlpService().getTimeout();
        String endpoint = serviceUrl + "/sentiment/analyze";

        try {
            log.info("调用Python NLP服务: {}", endpoint);

            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("text", text);

            HttpResponse response = HttpRequest.post(endpoint)
                    .header("Content-Type", "application/json")
                    .body(JSONUtil.toJsonStr(requestBody))
                    .timeout(timeout)
                    .execute();

            if (response.isOk()) {
                JSONObject json = JSONUtil.parseObj(response.body());
                return parsePythonResponse(json);
            } else {
                log.error("Python NLP服务返回错误: status={}, body={}", response.getStatus(), response.body());
                return null;
            }

        } catch (Exception e) {
            log.error("调用Python NLP服务失败: {}", e.getMessage());
            return null;
        }
    }

    private EmotionAnalysisResultDTO analyzeWithHybrid(String text) {
        EmotionAnalysisResultDTO pythonResult = analyzeWithPythonService(text);

        if (pythonResult != null) {
            double confidence = pythonResult.getConfidence() != null 
                    ? pythonResult.getConfidence().doubleValue() 
                    : 0.0;
            
            double threshold = properties.getNlpService().getConfidenceThreshold();
            
            if (confidence >= threshold) {
                log.debug("Python结果置信度{} >= 阈值{}，直接使用", confidence, threshold);
                return pythonResult;
            } else {
                log.debug("Python结果置信度{} < 阈值{}，使用关键词分析补充", confidence, threshold);
            }
        }

        return null;
    }

    private EmotionAnalysisResultDTO parsePythonResponse(JSONObject json) {
        EmotionAnalysisResultDTO result = new EmotionAnalysisResultDTO();

        result.setEmotionType(json.getStr("emotion_type", "neutral"));
        result.setDepressionScore(parseBigDecimal(json, "depression_score"));
        result.setAnxietyScore(parseBigDecimal(json, "anxiety_score"));
        result.setLonelinessScore(parseBigDecimal(json, "loneliness_score"));
        result.setHappinessScore(parseBigDecimal(json, "happiness_score"));
        result.setConfidence(parseBigDecimal(json, "confidence"));
        result.setNeedAlert(json.getBool("need_alert", false));
        result.setAlertMessage(json.getStr("alert_message"));

        double depression = result.getDepressionScore() != null 
                ? result.getDepressionScore().doubleValue() : 0;
        double anxiety = result.getAnxietyScore() != null 
                ? result.getAnxietyScore().doubleValue() : 0;
        double loneliness = result.getLonelinessScore() != null 
                ? result.getLonelinessScore().doubleValue() : 0;

        double depressionThreshold = properties.getThreshold().getDepression();
        double anxietyThreshold = properties.getThreshold().getAnxiety();
        double lonelinessThreshold = properties.getThreshold().getLoneliness();

        boolean needAlert = depression > depressionThreshold
                || anxiety > anxietyThreshold
                || loneliness > lonelinessThreshold;

        result.setNeedAlert(needAlert);

        if (needAlert && result.getAlertMessage() == null) {
            result.setAlertMessage(buildAlertMessage(depression, anxiety, loneliness));
        }

        return result;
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

    private EmotionAnalysisResultDTO createNeutralResult() {
        EmotionAnalysisResultDTO result = new EmotionAnalysisResultDTO();
        result.setEmotionType("neutral");
        result.setDepressionScore(BigDecimal.ZERO);
        result.setAnxietyScore(BigDecimal.ZERO);
        result.setLonelinessScore(BigDecimal.ZERO);
        result.setHappinessScore(new BigDecimal("0.5"));
        result.setConfidence(new BigDecimal("0.5"));
        result.setNeedAlert(false);
        return result;
    }

    private AnalysisMode getAnalysisMode() {
        String modeStr = properties.getNlpService().getMode();
        if (modeStr == null) {
            return AnalysisMode.HYBRID;
        }
        switch (modeStr.toLowerCase()) {
            case "python":
            case "python_only":
                return AnalysisMode.PYTHON_ONLY;
            case "keyword":
            case "keyword_only":
                return AnalysisMode.KEYWORD_ONLY;
            case "hybrid":
            default:
                return AnalysisMode.HYBRID;
        }
    }

    public boolean isPythonServiceAvailable() {
        String serviceUrl = properties.getNlpService().getPythonServiceUrl();
        if (serviceUrl == null || serviceUrl.isEmpty()) {
            return false;
        }

        try {
            HttpResponse response = HttpRequest.get(serviceUrl + "/health")
                    .timeout(5000)
                    .execute();
            return response.isOk();
        } catch (Exception e) {
            return false;
        }
    }
}
