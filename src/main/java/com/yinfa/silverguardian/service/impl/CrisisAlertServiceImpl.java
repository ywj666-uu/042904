package com.yinfa.silverguardian.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yinfa.silverguardian.config.EmotionThresholdProperties;
import com.yinfa.silverguardian.dto.EmotionAnalysisResultDTO;
import com.yinfa.silverguardian.entity.CrisisAlert;
import com.yinfa.silverguardian.entity.GuardianContact;
import com.yinfa.silverguardian.entity.User;
import com.yinfa.silverguardian.mapper.CrisisAlertMapper;
import com.yinfa.silverguardian.mapper.GuardianContactMapper;
import com.yinfa.silverguardian.mapper.UserMapper;
import com.yinfa.silverguardian.service.CrisisAlertService;
import com.yinfa.silverguardian.util.UserContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class CrisisAlertServiceImpl extends ServiceImpl<CrisisAlertMapper, CrisisAlert> implements CrisisAlertService {

    @Resource
    private UserMapper userMapper;

    @Resource
    private GuardianContactMapper guardianContactMapper;

    @Resource
    private EmotionThresholdProperties properties;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createAlertIfNeeded(Long userId, EmotionAnalysisResultDTO result, Integer sourceType, Long sourceId) {
        if (!result.getNeedAlert()) {
            return;
        }

        int duplicateHours = properties.getAlertLevel().getDuplicateCheckHours();
        LocalDateTime checkTime = LocalDateTime.now().minusHours(duplicateHours);
        LambdaQueryWrapper<CrisisAlert> checkWrapper = new LambdaQueryWrapper<>();
        checkWrapper.eq(CrisisAlert::getUserId, userId)
                .ge(CrisisAlert::getCreateTime, checkTime)
                .in(CrisisAlert::getStatus, 1, 2);
        List<CrisisAlert> recentAlerts = this.list(checkWrapper);
        
        if (!recentAlerts.isEmpty()) {
            log.info("用户 {} {}小时内已有待处理预警，跳过创建", userId, duplicateHours);
            return;
        }

        int alertType = determineAlertType(result);
        int alertLevel = determineAlertLevel(result);

        User user = userMapper.selectById(userId);
        
        String description = buildAlertDescription(user, result, sourceType, sourceId);

        Map<String, Object> emotionScores = new HashMap<>();
        emotionScores.put("depression", result.getDepressionScore());
        emotionScores.put("anxiety", result.getAnxietyScore());
        emotionScores.put("loneliness", result.getLonelinessScore());
        emotionScores.put("happiness", result.getHappinessScore());

        CrisisAlert alert = new CrisisAlert();
        alert.setUserId(userId);
        alert.setAlertType(alertType);
        alert.setAlertLevel(alertLevel);
        alert.setTriggerSource(sourceType + ":" + sourceId);
        alert.setDescription(description);
        alert.setEmotionScores(JSONUtil.toJsonStr(emotionScores));
        alert.setIsNotified(0);
        alert.setIsHandled(0);
        alert.setStatus(1);
        alert.setCreateTime(LocalDateTime.now());
        alert.setUpdateTime(LocalDateTime.now());

        this.save(alert);
        log.warn("创建危机预警: alertId={}, userId={}, alertLevel={}, description={}", 
                alert.getId(), userId, alertLevel, description);

        if (alertLevel == 3 && properties.getAlertLevel().getSevere().isAutoNotifyGuardian()) {
            notifyGuardians(alert.getId());
        }
    }

    @Override
    public Page<CrisisAlert> getAlertPage(Integer pageNum, Integer pageSize, Integer alertLevel, Integer status) {
        Page<CrisisAlert> page = new Page<>(pageNum, pageSize);
        
        LambdaQueryWrapper<CrisisAlert> wrapper = new LambdaQueryWrapper<>();
        if (alertLevel != null) {
            wrapper.eq(CrisisAlert::getAlertLevel, alertLevel);
        }
        if (status != null) {
            wrapper.eq(CrisisAlert::getStatus, status);
        }
        wrapper.orderByDesc(CrisisAlert::getAlertLevel)
                .orderByDesc(CrisisAlert::getCreateTime);
        
        Page<CrisisAlert> result = this.page(page, wrapper);
        fillUserInfo(result.getRecords());
        return result;
    }

    @Override
    public List<CrisisAlert> getPendingAlerts() {
        LambdaQueryWrapper<CrisisAlert> wrapper = new LambdaQueryWrapper<>();
        wrapper.in(CrisisAlert::getStatus, 1, 2)
                .orderByDesc(CrisisAlert::getAlertLevel)
                .orderByAsc(CrisisAlert::getCreateTime);
        
        List<CrisisAlert> alerts = this.list(wrapper);
        fillUserInfo(alerts);
        return alerts;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handleAlert(Long alertId, String remark) {
        Long handlerId = UserContext.getUserId();
        CrisisAlert alert = this.getById(alertId);
        
        if (alert == null) {
            throw new IllegalArgumentException("预警记录不存在");
        }
        
        if (alert.getStatus() == 3 || alert.getStatus() == 0) {
            throw new IllegalStateException("该预警已处理或已忽略");
        }

        alert.setIsHandled(1);
        alert.setHandledBy(handlerId);
        alert.setHandledTime(LocalDateTime.now());
        alert.setHandleRemark(remark);
        alert.setStatus(3);
        alert.setUpdateTime(LocalDateTime.now());

        this.updateById(alert);
        log.info("预警已处理: alertId={}, handlerId={}, remark={}", alertId, handlerId, remark);
    }

    @Override
    @Async
    @Transactional(rollbackFor = Exception.class)
    public void notifyGuardians(Long alertId) {
        CrisisAlert alert = this.getById(alertId);
        if (alert == null || alert.getIsNotified() == 1) {
            return;
        }

        User user = userMapper.selectById(alert.getUserId());
        if (user == null) {
            return;
        }

        LambdaQueryWrapper<GuardianContact> guardianWrapper = new LambdaQueryWrapper<>();
        guardianWrapper.eq(GuardianContact::getUserId, alert.getUserId())
                .orderByDesc(GuardianContact::getIsPrimary);
        List<GuardianContact> guardians = guardianContactMapper.selectList(guardianWrapper);

        if (guardians.isEmpty()) {
            log.warn("用户 {} 没有设置监护人联系人，无法通知", alert.getUserId());
            return;
        }

        String levelDesc = getAlertLevelDesc(alert.getAlertLevel());
        String typeDesc = getAlertTypeDesc(alert.getAlertType());
        String message = String.format(
                "【银发守护危机预警】用户%s（手机号：%s）检测到%s风险，预警等级：%s。预警详情：%s。请及时关注并联系用户。",
                user.getNickname() != null ? user.getNickname() : user.getUsername(),
                user.getPhone() != null ? user.getPhone() : "未知",
                typeDesc,
                levelDesc,
                alert.getDescription()
        );

        for (GuardianContact guardian : guardians) {
            log.info("发送预警通知给监护人: name={}, phone={}, message={}", 
                    guardian.getGuardianName(), guardian.getGuardianPhone(), message);
        }

        alert.setIsNotified(1);
        alert.setNotifiedTime(LocalDateTime.now());
        alert.setUpdateTime(LocalDateTime.now());
        this.updateById(alert);
    }

    @Override
    public Map<String, Object> getAlertStatistics() {
        Map<String, Object> result = new LinkedHashMap<>();
        
        long total = this.count();
        result.put("total", total);
        
        Map<String, Long> statusStats = new LinkedHashMap<>();
        statusStats.put("pending", this.count(buildStatusWrapper(1)));
        statusStats.put("handling", this.count(buildStatusWrapper(2)));
        statusStats.put("handled", this.count(buildStatusWrapper(3)));
        statusStats.put("ignored", this.count(buildStatusWrapper(0)));
        result.put("statusStats", statusStats);
        
        Map<String, Long> levelStats = new LinkedHashMap<>();
        levelStats.put("mild", this.count(buildLevelWrapper(1)));
        levelStats.put("moderate", this.count(buildLevelWrapper(2)));
        levelStats.put("severe", this.count(buildLevelWrapper(3)));
        result.put("levelStats", levelStats);
        
        result.put("pendingAlerts", getPendingAlerts().size());
        
        return result;
    }

    @Override
    public List<CrisisAlert> getUserAlerts(Long userId) {
        LambdaQueryWrapper<CrisisAlert> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(CrisisAlert::getUserId, userId)
                .orderByDesc(CrisisAlert::getCreateTime)
                .last("LIMIT 20");
        
        return this.list(wrapper);
    }

    private int determineAlertType(EmotionAnalysisResultDTO result) {
        BigDecimal depression = result.getDepressionScore();
        BigDecimal anxiety = result.getAnxietyScore();
        BigDecimal loneliness = result.getLonelinessScore();

        if (depression == null) depression = BigDecimal.ZERO;
        if (anxiety == null) anxiety = BigDecimal.ZERO;
        if (loneliness == null) loneliness = BigDecimal.ZERO;

        if (depression.compareTo(anxiety) >= 0 && depression.compareTo(loneliness) >= 0 
                && depression.doubleValue() > 0) {
            return 1;
        } else if (anxiety.compareTo(depression) >= 0 && anxiety.compareTo(loneliness) >= 0
                && anxiety.doubleValue() > 0) {
            return 2;
        } else if (loneliness.doubleValue() > 0) {
            return 3;
        }
        return 4;
    }

    private int determineAlertLevel(EmotionAnalysisResultDTO result) {
        double depression = result.getDepressionScore() != null ? result.getDepressionScore().doubleValue() : 0;
        double anxiety = result.getAnxietyScore() != null ? result.getAnxietyScore().doubleValue() : 0;
        double loneliness = result.getLonelinessScore() != null ? result.getLonelinessScore().doubleValue() : 0;

        double depressionThreshold = properties.getThreshold().getDepression();
        double anxietyThreshold = properties.getThreshold().getAnxiety();
        double lonelinessThreshold = properties.getThreshold().getLoneliness();

        double severeSingleThreshold = properties.getAlertLevel().getSevere().getSingleThreshold();
        double severeCombinedThreshold = properties.getAlertLevel().getSevere().getCombinedThreshold();
        double moderateSingleThreshold = properties.getAlertLevel().getModerate().getSingleThreshold();

        if (depression > severeSingleThreshold || anxiety > severeSingleThreshold || 
            (depression > depressionThreshold && anxiety > anxietyThreshold && loneliness > lonelinessThreshold)) {
            return 3;
        }
        
        if (depression > moderateSingleThreshold || anxiety > moderateSingleThreshold || 
            (depression > depressionThreshold && anxiety > anxietyThreshold)) {
            return 2;
        }
        
        return 1;
    }

    private String buildAlertDescription(User user, EmotionAnalysisResultDTO result, 
                                          Integer sourceType, Long sourceId) {
        StringBuilder description = new StringBuilder();
        
        String sourceDesc = getSourceDesc(sourceType);
        description.append("检测到用户")
                .append(user.getNickname() != null ? user.getNickname() : user.getUsername())
                .append("在").append(sourceDesc).append("中表达了可能存在心理困扰的内容。");
        
        if (result.getAlertMessage() != null) {
            description.append(" ").append(result.getAlertMessage());
        }
        
        return description.toString();
    }

    private String getSourceDesc(Integer sourceType) {
        if (sourceType == null) return "未知来源";
        switch (sourceType) {
            case 1: return "日记";
            case 2: return "论坛帖子";
            case 3: return "论坛评论";
            case 4: return "语音";
            default: return "未知来源";
        }
    }

    private String getAlertLevelDesc(Integer level) {
        if (level == null) return "未知";
        switch (level) {
            case 1: return "轻度";
            case 2: return "中度";
            case 3: return "重度";
            default: return "未知";
        }
    }

    private String getAlertTypeDesc(Integer type) {
        if (type == null) return "未知";
        switch (type) {
            case 1: return "抑郁倾向";
            case 2: return "焦虑倾向";
            case 3: return "孤独倾向";
            case 4: return "综合风险";
            default: return "未知";
        }
    }

    private void fillUserInfo(List<CrisisAlert> alerts) {
        if (alerts == null || alerts.isEmpty()) return;
        
        Set<Long> userIds = alerts.stream()
                .map(CrisisAlert::getUserId)
                .collect(Collectors.toSet());
        
        Set<Long> handlerIds = alerts.stream()
                .map(CrisisAlert::getHandledBy)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        
        Set<Long> allIds = new HashSet<>();
        allIds.addAll(userIds);
        allIds.addAll(handlerIds);
        
        if (allIds.isEmpty()) return;
        
        List<User> users = userMapper.selectBatchIds(new ArrayList<>(allIds));
        Map<Long, User> userMap = users.stream()
                .collect(Collectors.toMap(User::getId, u -> u));
        
        for (CrisisAlert alert : alerts) {
            User user = userMap.get(alert.getUserId());
            if (user != null) {
                alert.setUserName(user.getNickname() != null ? user.getNickname() : user.getUsername());
                alert.setUserPhone(user.getPhone());
            }
            
            if (alert.getHandledBy() != null) {
                User handler = userMap.get(alert.getHandledBy());
                if (handler != null) {
                    alert.setHandlerName(handler.getNickname() != null ? handler.getNickname() : handler.getUsername());
                }
            }
        }
    }

    private LambdaQueryWrapper<CrisisAlert> buildStatusWrapper(Integer status) {
        LambdaQueryWrapper<CrisisAlert> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(CrisisAlert::getStatus, status);
        return wrapper;
    }

    private LambdaQueryWrapper<CrisisAlert> buildLevelWrapper(Integer level) {
        LambdaQueryWrapper<CrisisAlert> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(CrisisAlert::getAlertLevel, level);
        return wrapper;
    }
}
