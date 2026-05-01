package com.silverguardian.controller;

import com.silverguardian.common.Result;
import com.silverguardian.common.UserContext;
import com.silverguardian.dto.EmotionTrendDTO;
import com.silverguardian.dto.RiskProfileDTO;
import com.silverguardian.dto.VoiceEmotionDTO;
import com.silverguardian.service.VoiceEmotionAnalysisService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Slf4j
@Api(tags = "声纹情绪监测API")
@RestController
@RequestMapping("/api/voice-emotion")
@RequiredArgsConstructor
public class VoiceEmotionController {

    private final VoiceEmotionAnalysisService voiceEmotionAnalysisService;

    @ApiOperation("分析语音情绪（URL方式）")
    @PostMapping("/analyze/url")
    public Result<VoiceEmotionDTO> analyzeVoiceByUrl(
            @ApiParam("语音文件URL") @RequestParam String voiceUrl,
            @ApiParam("来源类型：call/diary/auto_monitor等") @RequestParam(required = false) String sourceType,
            @ApiParam("来源ID") @RequestParam(required = false) String sourceId) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        VoiceEmotionDTO result = voiceEmotionAnalysisService.analyzeVoiceFromUrl(
                userId, voiceUrl,
                sourceType != null ? sourceType : "manual",
                sourceId
        );

        return Result.success(result);
    }

    @ApiOperation("分析语音情绪（数据方式）")
    @PostMapping("/analyze/data")
    public Result<VoiceEmotionDTO> analyzeVoiceByData(
            @RequestBody VoiceEmotionDTO.VoiceAnalysisRequest request) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        request.setUserId(userId);
        VoiceEmotionDTO result = voiceEmotionAnalysisService.analyzeVoice(request);

        if (result != null) {
            voiceEmotionAnalysisService.saveAnalysisResult(
                    userId, result,
                    request.getSourceType() != null ? request.getSourceType() : "manual",
                    request.getSourceId()
            );
        }

        return Result.success(result);
    }

    @ApiOperation("获取用户语音情绪记录")
    @GetMapping("/records")
    public Result<List<VoiceEmotionDTO>> getUserRecords(
            @ApiParam("返回数量上限，默认20") @RequestParam(required = false) Integer limit) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        List<VoiceEmotionDTO> records = voiceEmotionAnalysisService.getUserRecords(
                userId, limit != null ? limit : 20
        );

        return Result.success(records);
    }

    @ApiOperation("获取用户预警记录")
    @GetMapping("/alerts")
    public Result<List<VoiceEmotionDTO>> getUserAlerts() {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        List<VoiceEmotionDTO> alerts = voiceEmotionAnalysisService.getUserAlerts(userId);
        return Result.success(alerts);
    }

    @ApiOperation("获取日期范围内的记录")
    @GetMapping("/records/date-range")
    public Result<List<VoiceEmotionDTO>> getRecordsByDateRange(
            @ApiParam("开始日期，格式：yyyy-MM-dd")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @ApiParam("结束日期，格式：yyyy-MM-dd")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        List<VoiceEmotionDTO> records = voiceEmotionAnalysisService.getUserRecordsByDateRange(
                userId, startDate, endDate
        );

        return Result.success(records);
    }

    @ApiOperation("获取情绪趋势图表数据")
    @GetMapping("/trend/chart")
    public Result<EmotionTrendDTO.TrendChartData> getEmotionTrendChart(
            @ApiParam("开始日期，格式：yyyy-MM-dd")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @ApiParam("结束日期，格式：yyyy-MM-dd")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        if (endDate == null) {
            endDate = LocalDate.now();
        }
        if (startDate == null) {
            startDate = endDate.minusDays(30);
        }

        EmotionTrendDTO.TrendChartData chartData = voiceEmotionAnalysisService.getEmotionTrendChart(
                userId, startDate, endDate
        );

        return Result.success(chartData);
    }

    @ApiOperation("获取抑郁趋势图表（最近N天）")
    @GetMapping("/trend/depression")
    public Result<EmotionTrendDTO.TrendChartData> getDepressionTrend(
            @ApiParam("天数，默认30") @RequestParam(required = false) Integer days) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        EmotionTrendDTO.TrendChartData chartData = voiceEmotionAnalysisService.getDepressionTrendChart(
                userId, days != null ? days : 30
        );

        return Result.success(chartData);
    }

    @ApiOperation("获取情绪统计信息")
    @GetMapping("/statistics")
    public Result<Map<String, Object>> getEmotionStatistics(
            @ApiParam("开始日期，格式：yyyy-MM-dd")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @ApiParam("结束日期，格式：yyyy-MM-dd")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        if (endDate == null) {
            endDate = LocalDate.now();
        }
        if (startDate == null) {
            startDate = endDate.minusDays(7);
        }

        Map<String, Object> stats = voiceEmotionAnalysisService.getEmotionStatistics(
                userId, startDate, endDate
        );

        return Result.success(stats);
    }

    @ApiOperation("生成风险评估报告")
    @PostMapping("/risk-profile/generate")
    public Result<RiskProfileDTO> generateRiskProfile() {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        RiskProfileDTO profile = voiceEmotionAnalysisService.generateRiskProfile(userId);
        return Result.success(profile);
    }

    @ApiOperation("获取指定日期范围的风险评估")
    @GetMapping("/risk-profile/date-range")
    public Result<RiskProfileDTO> getRiskProfileByDateRange(
            @ApiParam("开始日期，格式：yyyy-MM-dd")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @ApiParam("结束日期，格式：yyyy-MM-dd")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        RiskProfileDTO profile = voiceEmotionAnalysisService.generateRiskProfileForPeriod(
                userId, startDate, endDate
        );

        return Result.success(profile);
    }

    @ApiOperation("获取情绪分布")
    @GetMapping("/emotion-distribution")
    public Result<Map<String, Integer>> getEmotionDistribution(
            @ApiParam("开始日期，格式：yyyy-MM-dd")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @ApiParam("结束日期，格式：yyyy-MM-dd")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        if (endDate == null) {
            endDate = LocalDate.now();
        }
        if (startDate == null) {
            startDate = endDate.minusDays(30);
        }

        Map<String, Integer> distribution = voiceEmotionAnalysisService.getEmotionDistribution(
                userId, startDate, endDate
        );

        return Result.success(distribution);
    }

    @ApiOperation("统计最近预警数量")
    @GetMapping("/alerts/count-recent")
    public Result<Integer> countRecentAlerts(
            @ApiParam("天数，默认7") @RequestParam(required = false) Integer days) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        Integer count = voiceEmotionAnalysisService.countRecentAlerts(
                userId, days != null ? days : 7
        );

        return Result.success(count);
    }

    @ApiOperation("处理待发送预警（管理员接口）")
    @PostMapping("/admin/process-alerts")
    public Result<String> processPendingAlerts() {
        voiceEmotionAnalysisService.processPendingAlerts();
        return Result.success("待处理预警已处理完成");
    }

    @ApiOperation("获取待发送预警列表（管理员接口）")
    @GetMapping("/admin/unsent-alerts")
    public Result<List<Map<String, Object>>> getUnsentAlerts() {
        List<Map<String, Object>> alerts = voiceEmotionAnalysisService.getUnsentAlerts();
        return Result.success(alerts);
    }

    @ApiOperation("执行每日趋势聚合（定时任务接口）")
    @PostMapping("/admin/daily-aggregation")
    public Result<String> executeDailyAggregation(
            @ApiParam("日期，默认今天")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        if (date == null) {
            date = LocalDate.now();
        }
        voiceEmotionAnalysisService.processDailyTrendAggregation(date);
        return Result.success("每日趋势聚合完成: " + date);
    }

    @ApiOperation("执行每周风险评估（定时任务接口）")
    @PostMapping("/admin/weekly-assessment")
    public Result<String> executeWeeklyAssessment(
            @ApiParam("周结束日期，默认今天")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekEndDate) {
        if (weekEndDate == null) {
            weekEndDate = LocalDate.now();
        }
        voiceEmotionAnalysisService.processWeeklyRiskAssessment(weekEndDate);
        return Result.success("每周风险评估完成，周结束日期: " + weekEndDate);
    }
}
