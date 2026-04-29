package com.yinfa.silverguardian.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yinfa.silverguardian.dto.EmotionAnalysisResultDTO;
import com.yinfa.silverguardian.entity.CrisisAlert;

import java.util.List;
import java.util.Map;

public interface CrisisAlertService extends IService<CrisisAlert> {

    void createAlertIfNeeded(Long userId, EmotionAnalysisResultDTO result, Integer sourceType, Long sourceId);

    Page<CrisisAlert> getAlertPage(Integer pageNum, Integer pageSize, Integer alertLevel, Integer status);

    List<CrisisAlert> getPendingAlerts();

    void handleAlert(Long alertId, String remark);

    void notifyGuardians(Long alertId);

    Map<String, Object> getAlertStatistics();

    List<CrisisAlert> getUserAlerts(Long userId);
}
