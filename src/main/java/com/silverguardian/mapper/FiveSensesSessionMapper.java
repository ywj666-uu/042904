package com.silverguardian.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.silverguardian.entity.FiveSensesSession;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface FiveSensesSessionMapper extends BaseMapper<FiveSensesSession> {

    List<FiveSensesSession> findByUserId(Long userId);

    List<FiveSensesSession> findActiveByUserId(Long userId);

    FiveSensesSession findLatestByUserId(Long userId);
}
