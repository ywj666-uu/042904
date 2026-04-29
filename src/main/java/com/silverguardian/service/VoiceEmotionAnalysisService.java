package com.silverguardian.service;

import com.silverguardian.dto.EmotionTrendDTO;
import com.silverguardian.dto.RiskProfileDTO;
import com.silverguardian.dto.VoiceEmotionDTO;
import com.silverguardian.entity.VoiceEmotionRecord;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface VoiceEmotionAnalysisService {

    VoiceEmotionDTO analyzeVoice(VoiceEmotionDTO.VoiceAnalysisRequest request);

    VoiceEmotionDTO analyzeVoiceFromUrl(Long userId, String voiceUrl, String sourceType, String sourceId);

    VoiceEmotionRecord saveAnalysisResult(Long userId, VoiceEmotionDTO dto, String sourceType, String sourceId);

    List<VoiceEmotionDTO> getUserRecords(Long userId, Integer limit);

    List<VoiceEmotionDTO> getUserAlerts(Long userId);

    List<VoiceEmotionDTO> getUserRecordsByDateRange(Long userId, LocalDate startDate, LocalDate endDate);

    EmotionTrendDTO.TrendChartData getEmotionTrendChart(Long userId, LocalDate startDate, LocalDate endDate);

    EmotionTrendDTO.TrendChartData getDepressionTrendChart(Long userId, Integer days);

    Map<String, Object> getEmotionStatistics(Long userId, LocalDate startDate, LocalDate endDate);

    RiskProfileDTO generateRiskProfile(Long userId);

    RiskProfileDTO generateRiskProfileForPeriod(Long userId, LocalDate startDate, LocalDate endDate);

    String assessRiskLevel(Double depressionScore, Double anxietyScore, Integer alertCount);

    boolean needsGuardianNotification(RiskProfileDTO profile);

    void sendGuardianAlert(Long userId, RiskProfileDTO profile);

    void processPendingAlerts();

    void processDailyTrendAggregation(LocalDate date);

    void processWeeklyRiskAssessment(LocalDate weekEndDate);

    List<Map<String, Object>> getUnsentAlerts();

    Integer countRecentAlerts(Long userId, Integer days);

    Map<String, Integer> getEmotionDistribution(Long userId, LocalDate startDate, LocalDate endDate);
}
