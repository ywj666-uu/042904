package com.yinfa.silverguardian.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yinfa.silverguardian.entity.DialectConfig;
import com.yinfa.silverguardian.entity.UserDialect;
import com.yinfa.silverguardian.mapper.DialectConfigMapper;
import com.yinfa.silverguardian.mapper.UserDialectMapper;
import com.yinfa.silverguardian.service.DialectService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.PostConstruct;
import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
public class DialectServiceImpl extends ServiceImpl<DialectConfigMapper, DialectConfig> implements DialectService {

    @Resource
    private UserDialectMapper userDialectMapper;

    private final Map<String, DialectConfig> dialectCache = new ConcurrentHashMap<>();
    private final Map<String, String> asrModelCache = new ConcurrentHashMap<>();

    @PostConstruct
    public void init() {
        loadDialectConfigs();
    }

    private void loadDialectConfigs() {
        List<DialectConfig> configs = list(
                new LambdaQueryWrapper<DialectConfig>()
                        .eq(DialectConfig::getStatus, 1)
                        .orderByAsc(DialectConfig::getSortOrder)
        );

        if (configs.isEmpty()) {
            log.info("数据库中没有方言配置，使用默认配置");
            initDefaultDialects();
            return;
        }

        for (DialectConfig config : configs) {
            dialectCache.put(config.getDialectCode(), config);
            asrModelCache.put(config.getDialectCode(), config.getAsrModel());
        }

        log.info("已加载 {} 种方言配置", dialectCache.size());
    }

    private void initDefaultDialects() {
        saveDefaultDialect("cmn", "普通话", "全国", "openai/whisper-small", "zh", "标准普通话");
        saveDefaultDialect("yue", "粤语", "广东、广西、香港", "openai/whisper-small", "zh-yue", "广东话、广府话");
        saveDefaultDialect("hak", "客家话", "广东、福建、江西", "openai/whisper-small", "zh-hak", "客家方言");
        saveDefaultDialect("nan", "闽南语", "福建、台湾", "openai/whisper-small", "zh-nan", "福建话、台语");
        saveDefaultDialect("wuu", "吴语", "上海、江苏、浙江", "openai/whisper-small", "zh-wuu", "上海话、江浙话");
        saveDefaultDialect("cdo", "闽东语", "福建福州", "openai/whisper-small", "zh-cdo", "福州话");
        saveDefaultDialect("czh", "徽语", "安徽", "openai/whisper-small", "zh-czh", "徽州话");
        saveDefaultDialect("gan", "赣语", "江西", "openai/whisper-small", "zh-gan", "江西话");
        saveDefaultDialect("hsn", "湘语", "湖南", "openai/whisper-small", "zh-hsn", "湖南话");
        saveDefaultDialect("mnp", "闽北语", "福建北部", "openai/whisper-small", "zh-mnp", "建瓯话");
        saveDefaultDialect("cpx", "莆仙语", "福建莆田", "openai/whisper-small", "zh-cpx", "莆田话");
        saveDefaultDialect("jin", "晋语", "山西、内蒙古", "openai/whisper-small", "zh-jin", "山西话");
        saveDefaultDialect("yue-sz", "四川话", "四川、重庆", "openai/whisper-small", "zh-yue-sz", "川语、巴蜀方言");
    }

    private void saveDefaultDialect(String code, String name, String region, 
                                     String model, String langCode, String desc) {
        DialectConfig config = new DialectConfig();
        config.setDialectCode(code);
        config.setDialectName(name);
        config.setRegion(region);
        config.setAsrModel(model);
        config.setLanguageCode(langCode);
        config.setDescription(desc);
        config.setSortOrder(dialectCache.size() + 1);
        config.setStatus(1);
        config.setCreateTime(LocalDateTime.now());
        config.setUpdateTime(LocalDateTime.now());
        config.setIsDeleted(0);

        save(config);
        dialectCache.put(code, config);
        asrModelCache.put(code, model);
    }

    @Override
    public List<DialectConfig> getAllSupportedDialects() {
        return list(
                new LambdaQueryWrapper<DialectConfig>()
                        .eq(DialectConfig::getStatus, 1)
                        .orderByAsc(DialectConfig::getSortOrder)
        );
    }

    @Override
    public DialectConfig getDialectByCode(String dialectCode) {
        DialectConfig cached = dialectCache.get(dialectCode);
        if (cached != null) {
            return cached;
        }

        DialectConfig config = getOne(
                new LambdaQueryWrapper<DialectConfig>()
                        .eq(DialectConfig::getDialectCode, dialectCode)
                        .eq(DialectConfig::getStatus, 1)
        );

        if (config != null) {
            dialectCache.put(dialectCode, config);
        }
        return config;
    }

    @Override
    public UserDialect getUserPrimaryDialect(Long userId) {
        return userDialectMapper.selectOne(
                new LambdaQueryWrapper<UserDialect>()
                        .eq(UserDialect::getUserId, userId)
                        .eq(UserDialect::getIsPrimary, true)
                        .orderByDesc(UserDialect::getConfidence)
                        .last("LIMIT 1")
        );
    }

    @Override
    public List<UserDialect> getUserDialects(Long userId) {
        return userDialectMapper.selectList(
                new LambdaQueryWrapper<UserDialect>()
                        .eq(UserDialect::getUserId, userId)
                        .orderByDesc(UserDialect::getIsPrimary)
                        .orderByDesc(UserDialect::getConfidence)
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setUserDialect(Long userId, String dialectCode, Integer confidence, Boolean autoDetected) {
        userDialectMapper.delete(
                new LambdaQueryWrapper<UserDialect>()
                        .eq(UserDialect::getUserId, userId)
                        .eq(UserDialect::getDialectCode, dialectCode)
        );

        UserDialect dialect = new UserDialect();
        dialect.setUserId(userId);
        dialect.setDialectCode(dialectCode);

        DialectConfig config = getDialectByCode(dialectCode);
        if (config != null) {
            dialect.setDialectName(config.getDialectName());
        }

        dialect.setConfidence(confidence != null ? confidence : 100);
        dialect.setIsPrimary(true);
        dialect.setAutoDetected(autoDetected != null ? autoDetected : false);
        dialect.setCreateTime(LocalDateTime.now());
        dialect.setUpdateTime(LocalDateTime.now());

        userDialectMapper.insert(dialect);

        log.info("用户 {} 设置方言: {} (置信度: {})", userId, dialectCode, confidence);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateAutoDetectedDialect(Long userId, String dialectCode, Integer confidence) {
        UserDialect existingPrimary = getUserPrimaryDialect(userId);
        
        if (existingPrimary != null && !existingPrimary.getAutoDetected()) {
            log.info("用户 {} 已手动设置方言 {}, 跳过自动检测结果", userId, existingPrimary.getDialectCode());
            return;
        }

        if (existingPrimary != null) {
            if (existingPrimary.getDialectCode().equals(dialectCode)) {
                if (confidence > existingPrimary.getConfidence()) {
                    existingPrimary.setConfidence(confidence);
                    existingPrimary.setUpdateTime(LocalDateTime.now());
                    userDialectMapper.updateById(existingPrimary);
                    log.info("用户 {} 方言置信度更新: {} -> {}", userId, existingPrimary.getConfidence(), confidence);
                }
                return;
            }
        }

        setUserDialect(userId, dialectCode, confidence, true);
    }

    @Override
    public String getBestAsrModelForUser(Long userId) {
        UserDialect primaryDialect = getUserPrimaryDialect(userId);
        
        if (primaryDialect != null) {
            String model = asrModelCache.get(primaryDialect.getDialectCode());
            if (model != null) {
                return model;
            }
        }

        return "openai/whisper-small";
    }

    @Override
    public String getAsrModelByDialect(String dialectCode) {
        String model = asrModelCache.get(dialectCode);
        if (model != null) {
            return model;
        }
        return "openai/whisper-small";
    }
}
