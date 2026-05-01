package com.silverguardian.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.silverguardian.entity.NostalgiaSession;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Optional;

@Mapper
public interface NostalgiaSessionMapper extends BaseMapper<NostalgiaSession> {

    @Select("SELECT * FROM nostalgia_session WHERE user_id = #{userId} AND is_deleted = 0 ORDER BY created_at DESC")
    List<NostalgiaSession> findByUserId(@Param("userId") Long userId);

    @Select("SELECT * FROM nostalgia_session WHERE user_id = #{userId} AND status = #{status} AND is_deleted = 0 ORDER BY created_at DESC")
    List<NostalgiaSession> findByUserIdAndStatus(@Param("userId") Long userId, @Param("status") String status);

    @Select("SELECT * FROM nostalgia_session WHERE user_id = #{userId} AND target_decade = #{decade} AND is_deleted = 0 ORDER BY created_at DESC")
    List<NostalgiaSession> findByUserIdAndDecade(@Param("userId") Long userId, @Param("decade") Integer decade);

    @Select("SELECT * FROM nostalgia_session WHERE user_id = #{userId} AND status = 'active' AND is_deleted = 0 ORDER BY created_at DESC LIMIT 1")
    Optional<NostalgiaSession> findActiveSession(@Param("userId") Long userId);

    @Select("SELECT COUNT(*) FROM nostalgia_session WHERE user_id = #{userId} AND is_deleted = 0")
    Integer countByUserId(@Param("userId") Long userId);

    @Select("SELECT AVG(engagement_score) FROM nostalgia_session WHERE user_id = #{userId} AND is_deleted = 0 AND engagement_score IS NOT NULL")
    Float getAverageEngagement(@Param("userId") Long userId);

    @Select("SELECT AVG(emotional_depth) FROM nostalgia_session WHERE user_id = #{userId} AND is_deleted = 0 AND emotional_depth IS NOT NULL")
    Float getAverageEmotionalDepth(@Param("userId") Long userId);

    @Select("SELECT target_decade, COUNT(*) as cnt FROM nostalgia_session WHERE user_id = #{userId} AND is_deleted = 0 GROUP BY target_decade ORDER BY cnt DESC")
    List<org.apache.ibatis.session.ResultContext<?>> getDecadeDistribution(@Param("userId") Long userId);
}
