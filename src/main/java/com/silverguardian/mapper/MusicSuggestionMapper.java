package com.silverguardian.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.silverguardian.entity.MusicSuggestion;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface MusicSuggestionMapper extends BaseMapper<MusicSuggestion> {

    List<MusicSuggestion> findByUserId(Long userId);

    List<MusicSuggestion> findBySessionId(Long sessionId);

    List<MusicSuggestion> findPlayedByUserId(Long userId);
}
