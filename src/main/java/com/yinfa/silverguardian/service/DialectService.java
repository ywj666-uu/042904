package com.yinfa.silverguardian.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.yinfa.silverguardian.entity.DialectConfig;
import com.yinfa.silverguardian.entity.UserDialect;

import java.util.List;

public interface DialectService extends IService<DialectConfig> {

    List<DialectConfig> getAllSupportedDialects();

    DialectConfig getDialectByCode(String dialectCode);

    UserDialect getUserPrimaryDialect(Long userId);

    List<UserDialect> getUserDialects(Long userId);

    void setUserDialect(Long userId, String dialectCode, Integer confidence, Boolean autoDetected);

    void updateAutoDetectedDialect(Long userId, String dialectCode, Integer confidence);

    String getBestAsrModelForUser(Long userId);

    String getAsrModelByDialect(String dialectCode);
}
