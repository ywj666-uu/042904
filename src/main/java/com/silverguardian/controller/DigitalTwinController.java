package com.silverguardian.controller;

import com.silverguardian.common.Result;
import com.silverguardian.common.UserContext;
import com.silverguardian.dto.DigitalTwinDTO;
import com.silverguardian.entity.FamilyConnection;
import com.silverguardian.service.DigitalTwinService;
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
@Api(tags = "代际情感数字孪生API")
@RestController
@RequestMapping("/api/digital-twin")
@RequiredArgsConstructor
public class DigitalTwinController {

    private final DigitalTwinService digitalTwinService;

    @ApiOperation("获取监护人仪表盘")
    @GetMapping("/dashboard")
    public Result<DigitalTwinDTO.GuardianDashboardDTO> getGuardianDashboard() {
        Long guardianUserId = UserContext.getCurrentUserId();
        if (guardianUserId == null) {
            return Result.error("请先登录");
        }

        DigitalTwinDTO.GuardianDashboardDTO dashboard = digitalTwinService.getGuardianDashboard(guardianUserId);
        return Result.success(dashboard);
    }

    @ApiOperation("获取老人情绪摘要")
    @GetMapping("/elder/{elderUserId}/summary")
    public Result<DigitalTwinDTO.ElderSummaryDTO> getElderSummary(
            @PathVariable Long elderUserId) {
        Long currentUserId = UserContext.getCurrentUserId();
        if (currentUserId == null) {
            return Result.error("请先登录");
        }

        DigitalTwinDTO.ElderSummaryDTO summary = digitalTwinService.getElderSummary(elderUserId);
        return Result.success(summary);
    }

    @ApiOperation("获取老人情绪快照")
    @GetMapping("/elder/{elderUserId}/snapshot")
    public Result<DigitalTwinDTO.EmotionalSnapshotDTO> getEmotionalSnapshot(
            @PathVariable Long elderUserId,
            @ApiParam("快照日期，默认今天")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        Long currentUserId = UserContext.getCurrentUserId();
        if (currentUserId == null) {
            return Result.error("请先登录");
        }

        DigitalTwinDTO.EmotionalSnapshotDTO snapshot = digitalTwinService.getEmotionalSnapshot(elderUserId, date);
        return Result.success(snapshot);
    }

    @ApiOperation("获取情绪趋势图表数据")
    @GetMapping("/elder/{elderUserId}/trend")
    public Result<DigitalTwinDTO.EmotionTrendViewDTO> getEmotionTrend(
            @PathVariable Long elderUserId,
            @ApiParam("开始日期")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @ApiParam("结束日期")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @ApiParam("天数，默认30天")
            @RequestParam(required = false) Integer days) {
        Long currentUserId = UserContext.getCurrentUserId();
        if (currentUserId == null) {
            return Result.error("请先登录");
        }

        DigitalTwinDTO.EmotionTrendViewDTO trend;
        if (days != null) {
            trend = digitalTwinService.getEmotionTrendLastNDays(elderUserId, days);
        } else {
            if (endDate == null) {
                endDate = LocalDate.now();
            }
            if (startDate == null) {
                startDate = endDate.minusDays(30);
            }
            trend = digitalTwinService.getEmotionTrend(elderUserId, startDate, endDate);
        }

        return Result.success(trend);
    }

    @ApiOperation("获取老人风险评估报告")
    @GetMapping("/elder/{elderUserId}/risk-profile")
    public Result<DigitalTwinDTO.RiskProfileForGuardianDTO> getRiskProfile(
            @PathVariable Long elderUserId) {
        Long currentUserId = UserContext.getCurrentUserId();
        if (currentUserId == null) {
            return Result.error("请先登录");
        }

        DigitalTwinDTO.RiskProfileForGuardianDTO profile = digitalTwinService.getRiskProfileForGuardian(elderUserId);
        return Result.success(profile);
    }

    @ApiOperation("情绪模拟预测")
    @PostMapping("/simulate")
    public Result<DigitalTwinDTO.EmotionSimulationResult> simulateEmotion(
            @RequestBody DigitalTwinDTO.EmotionSimulationRequest request) {
        Long currentUserId = UserContext.getCurrentUserId();
        if (currentUserId == null) {
            return Result.error("请先登录");
        }

        DigitalTwinDTO.EmotionSimulationResult result = digitalTwinService.simulateEmotion(request);
        return Result.success(result);
    }

    @ApiOperation("获取老人的模拟记录")
    @GetMapping("/elder/{elderUserId}/simulations")
    public Result<List<DigitalTwinDTO.EmotionSimulationResult>> getSimulations(
            @PathVariable Long elderUserId,
            @ApiParam("返回数量限制，默认20")
            @RequestParam(required = false) Integer limit) {
        Long currentUserId = UserContext.getCurrentUserId();
        if (currentUserId == null) {
            return Result.error("请先登录");
        }

        List<DigitalTwinDTO.EmotionSimulationResult> simulations = digitalTwinService.getSimulationsForElder(
                elderUserId, limit != null ? limit : 20
        );

        return Result.success(simulations);
    }

    @ApiOperation("切换模拟记录收藏状态")
    @PostMapping("/simulation/{simulationId}/favorite")
    public Result<Void> toggleSimulationFavorite(
            @PathVariable Long simulationId) {
        Long currentUserId = UserContext.getCurrentUserId();
        if (currentUserId == null) {
            return Result.error("请先登录");
        }

        digitalTwinService.toggleSimulationFavorite(simulationId, currentUserId);
        return Result.success();
    }

    @ApiOperation("获取老人洞察列表")
    @GetMapping("/elder/{elderUserId}/insights")
    public Result<List<DigitalTwinDTO.InsightDTO>> getInsights(
            @PathVariable Long elderUserId,
            @ApiParam("洞察类型") @RequestParam(required = false) String type,
            @ApiParam("紧急程度") @RequestParam(required = false) String urgency,
            @ApiParam("返回数量限制，默认50") @RequestParam(required = false) Integer limit) {
        Long currentUserId = UserContext.getCurrentUserId();
        if (currentUserId == null) {
            return Result.error("请先登录");
        }

        List<DigitalTwinDTO.InsightDTO> insights = digitalTwinService.getInsightsForElder(
                elderUserId, type, urgency, limit != null ? limit : 50
        );

        return Result.success(insights);
    }

    @ApiOperation("获取未读洞察")
    @GetMapping("/insights/unread")
    public Result<List<DigitalTwinDTO.InsightDTO>> getUnreadInsights() {
        Long guardianUserId = UserContext.getCurrentUserId();
        if (guardianUserId == null) {
            return Result.error("请先登录");
        }

        List<DigitalTwinDTO.InsightDTO> insights = digitalTwinService.getUnreadInsightsForGuardian(guardianUserId);
        return Result.success(insights);
    }

    @ApiOperation("统计未读洞察数量")
    @GetMapping("/insights/unread/count")
    public Result<Integer> countUnreadInsights() {
        Long guardianUserId = UserContext.getCurrentUserId();
        if (guardianUserId == null) {
            return Result.success(0);
        }

        Integer count = digitalTwinService.countUnreadInsights(guardianUserId);
        return Result.success(count);
    }

    @ApiOperation("标记洞察为已读")
    @PostMapping("/insight/{insightId}/read")
    public Result<Void> markInsightAsRead(@PathVariable Long insightId) {
        Long guardianUserId = UserContext.getCurrentUserId();
        if (guardianUserId == null) {
            return Result.error("请先登录");
        }

        digitalTwinService.markInsightAsRead(insightId, guardianUserId);
        return Result.success();
    }

    @ApiOperation("标记所有洞察为已读")
    @PostMapping("/insights/read-all")
    public Result<Void> markAllInsightsAsRead() {
        Long guardianUserId = UserContext.getCurrentUserId();
        if (guardianUserId == null) {
            return Result.error("请先登录");
        }

        digitalTwinService.markAllInsightsAsRead(guardianUserId);
        return Result.success();
    }

    @ApiOperation("忽略洞察")
    @PostMapping("/insight/{insightId}/dismiss")
    public Result<Void> dismissInsight(@PathVariable Long insightId) {
        Long guardianUserId = UserContext.getCurrentUserId();
        if (guardianUserId == null) {
            return Result.error("请先登录");
        }

        digitalTwinService.dismissInsight(insightId, guardianUserId);
        return Result.success();
    }

    @ApiOperation("创建家庭连接请求")
    @PostMapping("/connection/request")
    public Result<FamilyConnection> createConnectionRequest(
            @RequestBody DigitalTwinDTO.ConnectionRequestDTO request) {
        Long guardianUserId = UserContext.getCurrentUserId();
        if (guardianUserId == null) {
            return Result.error("请先登录");
        }

        request.setGuardianUserId(guardianUserId);
        FamilyConnection connection = digitalTwinService.createConnectionRequest(request);

        return Result.success(connection);
    }

    @ApiOperation("确认家庭连接")
    @PostMapping("/connection/confirm")
    public Result<FamilyConnection> confirmConnection(
            @RequestBody DigitalTwinDTO.ConnectionConfirmDTO confirmDTO) {
        Long elderUserId = UserContext.getCurrentUserId();
        if (elderUserId == null) {
            return Result.error("请先登录");
        }

        FamilyConnection connection = digitalTwinService.confirmConnection(confirmDTO, elderUserId);
        return Result.success(connection);
    }

    @ApiOperation("获取监护人的家庭连接列表")
    @GetMapping("/connections/guardian")
    public Result<List<DigitalTwinDTO.FamilyConnectionDTO>> getGuardianConnections() {
        Long guardianUserId = UserContext.getCurrentUserId();
        if (guardianUserId == null) {
            return Result.error("请先登录");
        }

        List<DigitalTwinDTO.FamilyConnectionDTO> connections = digitalTwinService.getGuardianConnections(guardianUserId);
        return Result.success(connections);
    }

    @ApiOperation("获取老人的家庭连接列表")
    @GetMapping("/connections/elder")
    public Result<List<DigitalTwinDTO.FamilyConnectionDTO>> getElderConnections() {
        Long elderUserId = UserContext.getCurrentUserId();
        if (elderUserId == null) {
            return Result.error("请先登录");
        }

        List<DigitalTwinDTO.FamilyConnectionDTO> connections = digitalTwinService.getElderConnections(elderUserId);
        return Result.success(connections);
    }

    @ApiOperation("暂停家庭连接")
    @PostMapping("/connection/{connectionId}/suspend")
    public Result<Void> suspendConnection(@PathVariable Long connectionId) {
        Long guardianUserId = UserContext.getCurrentUserId();
        if (guardianUserId == null) {
            return Result.error("请先登录");
        }

        digitalTwinService.suspendConnection(connectionId, guardianUserId);
        return Result.success();
    }

    @ApiOperation("移除家庭连接")
    @DeleteMapping("/connection/{connectionId}")
    public Result<Void> removeConnection(@PathVariable Long connectionId) {
        Long userId = UserContext.getCurrentUserId();
        if (userId == null) {
            return Result.error("请先登录");
        }

        digitalTwinService.removeConnection(connectionId, userId);
        return Result.success();
    }

    @ApiOperation("获取沟通建议")
    @GetMapping("/elder/{elderUserId}/communication-advice")
    public Result<String> getCommunicationAdvice(
            @PathVariable Long elderUserId,
            @ApiParam("场景描述") @RequestParam(required = false) String situation) {
        Long currentUserId = UserContext.getCurrentUserId();
        if (currentUserId == null) {
            return Result.error("请先登录");
        }

        String advice = digitalTwinService.generateCommunicationAdvice(elderUserId, situation);
        return Result.success(advice);
    }

    @ApiOperation("获取推荐话题")
    @GetMapping("/elder/{elderUserId}/recommended-topics")
    public Result<List<String>> getRecommendedTopics(@PathVariable Long elderUserId) {
        Long currentUserId = UserContext.getCurrentUserId();
        if (currentUserId == null) {
            return Result.error("请先登录");
        }

        List<String> topics = digitalTwinService.getRecommendedTopics(elderUserId);
        return Result.success(topics);
    }

    @ApiOperation("获取应避免话题")
    @GetMapping("/elder/{elderUserId}/avoided-topics")
    public Result<List<String>> getAvoidedTopics(@PathVariable Long elderUserId) {
        Long currentUserId = UserContext.getCurrentUserId();
        if (currentUserId == null) {
            return Result.error("请先登录");
        }

        List<String> topics = digitalTwinService.getAvoidedTopics(elderUserId);
        return Result.success(topics);
    }

    @ApiOperation("对比前一时期（管理接口）")
    @GetMapping("/admin/elder/{elderUserId}/compare")
    public Result<Map<String, Object>> compareToPreviousPeriod(
            @PathVariable Long elderUserId,
            @ApiParam("结束日期，默认今天")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @ApiParam("对比天数，默认7天")
            @RequestParam(required = false) Integer days) {
        if (endDate == null) {
            endDate = LocalDate.now();
        }
        if (days == null) {
            days = 7;
        }

        Map<String, Object> comparison = digitalTwinService.compareToPreviousPeriod(elderUserId, endDate, days);
        return Result.success(comparison);
    }

    @ApiOperation("生成定期洞察（定时任务接口）")
    @PostMapping("/admin/generate-insights")
    public Result<Void> generatePeriodicInsights(
            @ApiParam("日期，默认今天")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        digitalTwinService.generatePeriodicInsights(date);
        return Result.success();
    }
}
