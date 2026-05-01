package com.silverguardian.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.silverguardian.entity.ScentSuggestion;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface ScentSuggestionMapper extends BaseMapper<ScentSuggestion> {

    List<ScentSuggestion> findByUserId(Long userId);

    List<ScentSuggestion> findBySessionId(Long sessionId);

    List<ScentSuggestion> findActivatedByUserId(Long userId);
}
