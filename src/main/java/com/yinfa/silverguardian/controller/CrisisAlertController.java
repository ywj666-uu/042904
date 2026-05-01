package com.yinfa.silverguardian.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yinfa.silverguardian.common.Result;
import com.yinfa.silverguardian.entity.CrisisAlert;
import com.yinfa.silverguardian.service.CrisisAlertService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.util.List;
import java.util.Map;

@Api(tags = "危机干预预警")
@RestController
@RequestMapping("/api/alert")
public class CrisisAlertController {

    @Resource
    private CrisisAlertService crisisAlertService;

    @ApiOperation("获取预警列表（管理员）")
    @GetMapping("/list")
    public Result<Page<CrisisAlert>> getAlertList(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) Integer alertLevel,
            @RequestParam(required = false) Integer status) {
        Page<CrisisAlert> page = crisisAlertService.getAlertPage(pageNum, pageSize, alertLevel, status);
        return Result.success(page);
    }

    @ApiOperation("获取待处理预警列表（管理员）")
    @GetMapping("/pending")
    public Result<List<CrisisAlert>> getPendingAlerts() {
        List<CrisisAlert> alerts = crisisAlertService.getPendingAlerts();
        return Result.success(alerts);
    }

    @ApiOperation("处理预警（管理员）")
    @PutMapping("/handle/{alertId}")
    public Result<Void> handleAlert(
            @PathVariable Long alertId,
            @RequestBody(required = false) Map<String, String> params) {
        String remark = params != null ? params.get("remark") : null;
        crisisAlertService.handleAlert(alertId, remark);
        return Result.success("处理成功", null);
    }

    @ApiOperation("手动通知监护人（管理员）")
    @PostMapping("/notify/{alertId}")
    public Result<Void> notifyGuardians(@PathVariable Long alertId) {
        crisisAlertService.notifyGuardians(alertId);
        return Result.success("通知已发送", null);
    }

    @ApiOperation("获取预警统计（管理员）")
    @GetMapping("/statistics")
    public Result<Map<String, Object>> getAlertStatistics() {
        Map<String, Object> statistics = crisisAlertService.getAlertStatistics();
        return Result.success(statistics);
    }

    @ApiOperation("获取预警详情")
    @GetMapping("/detail/{alertId}")
    public Result<CrisisAlert> getAlertDetail(@PathVariable Long alertId) {
        CrisisAlert alert = crisisAlertService.getById(alertId);
        if (alert == null) {
            return Result.error("预警记录不存在");
        }
        return Result.success(alert);
    }

    @ApiOperation("获取我的预警记录")
    @GetMapping("/my")
    public Result<List<CrisisAlert>> getMyAlerts() {
        Long userId = com.yinfa.silverguardian.util.UserContext.getUserId();
        List<CrisisAlert> alerts = crisisAlertService.getUserAlerts(userId);
        return Result.success(alerts);
    }
}
