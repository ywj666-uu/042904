package com.yinfa.silverguardian.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yinfa.silverguardian.common.Result;
import com.yinfa.silverguardian.dto.EmotionAnalysisResultDTO;
import com.yinfa.silverguardian.entity.EmotionAnalysis;
import com.yinfa.silverguardian.service.EmotionAnalysisService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Api(tags = "情感分析")
@RestController
@RequestMapping("/api/emotion")
public class EmotionAnalysisController {

    @Resource
    private EmotionAnalysisService emotionAnalysisService;

    @ApiOperation("分析文本情感（测试用）")
    @PostMapping("/analyze/text")
    public Result<EmotionAnalysisResultDTO> analyzeText(@RequestBody Map<String, String> params) {
        String text = params.get("text");
        EmotionAnalysisResultDTO result = emotionAnalysisService.analyzeTextInternal(text);
        return Result.success(result);
    }

    @ApiOperation("获取我的情感分析历史")
    @GetMapping("/history")
    public Result<Page<EmotionAnalysis>> getMyAnalysisHistory(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize) {
        Long userId = com.yinfa.silverguardian.util.UserContext.getUserId();
        Page<EmotionAnalysis> page = emotionAnalysisService.getUserAnalysisHistory(userId, pageNum, pageSize);
        return Result.success(page);
    }

    @ApiOperation("获取指定用户的情感分析历史（管理员）")
    @GetMapping("/history/{userId}")
    public Result<Page<EmotionAnalysis>> getUserAnalysisHistory(
            @PathVariable Long userId,
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize) {
        Page<EmotionAnalysis> page = emotionAnalysisService.getUserAnalysisHistory(userId, pageNum, pageSize);
        return Result.success(page);
    }

    @ApiOperation("获取情感趋势")
    @GetMapping("/trend")
    public Result<Map<String, Object>> getEmotionTrend(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate endDate) {
        Long userId = com.yinfa.silverguardian.util.UserContext.getUserId();
        
        if (startDate == null) {
            startDate = LocalDate.now().minusDays(30);
        }
        if (endDate == null) {
            endDate = LocalDate.now();
        }
        
        Map<String, Object> trend = emotionAnalysisService.getUserEmotionTrend(userId, startDate, endDate);
        return Result.success(trend);
    }

    @ApiOperation("获取最近的情感分析记录")
    @GetMapping("/recent")
    public Result<List<EmotionAnalysis>> getRecentAnalysis(
            @RequestParam(defaultValue = "5") Integer limit) {
        Long userId = com.yinfa.silverguardian.util.UserContext.getUserId();
        List<EmotionAnalysis> recent = emotionAnalysisService.getRecentAnalysis(userId, limit);
        return Result.success(recent);
    }
}
