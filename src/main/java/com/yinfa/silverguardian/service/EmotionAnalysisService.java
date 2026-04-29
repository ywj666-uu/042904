package com.yinfa.silverguardian.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yinfa.silverguardian.dto.EmotionAnalysisResultDTO;
import com.yinfa.silverguardian.entity.EmotionAnalysis;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface EmotionAnalysisService extends IService<EmotionAnalysis> {

    EmotionAnalysisResultDTO analyzeText(Long userId, String text, Integer sourceType, Long sourceId);

    EmotionAnalysisResultDTO analyzeVoice(Long userId, String voiceUrl, Integer sourceType, Long sourceId);

    Page<EmotionAnalysis> getUserAnalysisHistory(Long userId, Integer pageNum, Integer pageSize);

    Map<String, Object> getUserEmotionTrend(Long userId, LocalDate startDate, LocalDate endDate);

    List<EmotionAnalysis> getRecentAnalysis(Long userId, int limit);

    EmotionAnalysisResultDTO analyzeTextInternal(String text);

    EmotionAnalysisResultDTO analyzeVoiceInternal(String voiceUrl);
}
