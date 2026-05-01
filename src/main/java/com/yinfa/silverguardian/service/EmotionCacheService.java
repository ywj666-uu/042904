package com.yinfa.silverguardian.service;

import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.json.JSONUtil;
import com.yinfa.silverguardian.config.EmotionThresholdProperties;
import com.yinfa.silverguardian.dto.EmotionAnalysisResultDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class EmotionCacheService {

    @Resource
    private EmotionThresholdProperties properties;

    @Resource(required = false)
    private StringRedisTemplate stringRedisTemplate;

    @Resource(required = false)
    private RedisTemplate<String, Object> redisTemplate;

    public EmotionAnalysisResultDTO getFromCache(String text) {
        if (!isCacheEnabled()) {
            return null;
        }

        String cacheKey = buildCacheKey(text);
        
        try {
            if (redisTemplate != null) {
                Object cached = redisTemplate.opsForValue().get(cacheKey);
                if (cached != null) {
                    log.debug("从Redis缓存获取情感分析结果");
                    return (EmotionAnalysisResultDTO) cached;
                }
            } else if (stringRedisTemplate != null) {
                String cachedJson = stringRedisTemplate.opsForValue().get(cacheKey);
                if (cachedJson != null) {
                    log.debug("从Redis缓存获取情感分析结果(JSON)");
                    return JSONUtil.toBean(cachedJson, EmotionAnalysisResultDTO.class);
                }
            }
        } catch (Exception e) {
            log.warn("读取缓存失败: {}", e.getMessage());
        }
        
        return null;
    }

    public void saveToCache(String text, EmotionAnalysisResultDTO result) {
        if (!isCacheEnabled()) {
            return;
        }

        String cacheKey = buildCacheKey(text);
        int ttl = properties.getCache().getTtlSeconds();
        
        try {
            if (redisTemplate != null) {
                redisTemplate.opsForValue().set(cacheKey, result, ttl, TimeUnit.SECONDS);
                log.debug("情感分析结果已存入Redis缓存, key={}", cacheKey);
            } else if (stringRedisTemplate != null) {
                String json = JSONUtil.toJsonStr(result);
                stringRedisTemplate.opsForValue().set(cacheKey, json, ttl, TimeUnit.SECONDS);
                log.debug("情感分析结果已存入Redis缓存(JSON), key={}", cacheKey);
            }
        } catch (Exception e) {
            log.warn("写入缓存失败: {}", e.getMessage());
        }
    }

    public void evictCache(String text) {
        if (!isCacheEnabled()) {
            return;
        }

        String cacheKey = buildCacheKey(text);
        
        try {
            if (redisTemplate != null) {
                redisTemplate.delete(cacheKey);
            } else if (stringRedisTemplate != null) {
                stringRedisTemplate.delete(cacheKey);
            }
            log.debug("已清除缓存: key={}", cacheKey);
        } catch (Exception e) {
            log.warn("清除缓存失败: {}", e.getMessage());
        }
    }

    private boolean isCacheEnabled() {
        return properties.getCache() != null && properties.getCache().isEnabled();
    }

    private String buildCacheKey(String text) {
        String prefix = properties.getCache() != null ? properties.getCache().getKeyPrefix() : "emotion:analysis:";
        String textHash = DigestUtil.md5Hex(text);
        return prefix + textHash;
    }
}
