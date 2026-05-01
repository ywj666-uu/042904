package com.silverguardian.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.silverguardian.entity.EmotionTrend;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Mapper
public interface EmotionTrendMapper extends BaseMapper<EmotionTrend> {

    @Select("SELECT * FROM emotion_trend WHERE user_id = #{userId} AND is_deleted = 0 ORDER BY trend_date DESC")
    List<EmotionTrend> findByUserId(@Param("userId") Long userId);

    @Select("SELECT * FROM emotion_trend WHERE user_id = #{userId} AND trend_date BETWEEN #{startDate} AND #{endDate} AND is_deleted = 0 ORDER BY trend_date")
    List<EmotionTrend> findByUserIdAndDateRange(
            @Param("userId") Long userId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    @Select("SELECT * FROM emotion_trend WHERE user_id = #{userId} AND trend_date = #{date} AND is_deleted = 0")
    Optional<EmotionTrend> findByUserIdAndDate(
            @Param("userId") Long userId,
            @Param("date") LocalDate date);

    @Select("SELECT * FROM emotion_trend WHERE user_id = #{userId} AND trend_indicator = #{indicator} AND is_deleted = 0 ORDER BY trend_date DESC")
    List<EmotionTrend> findByUserIdAndTrendIndicator(
            @Param("userId") Long userId,
            @Param("indicator") String indicator);

    @Select("SELECT * FROM emotion_trend WHERE user_id = #{userId} AND needs_follow_up = 1 AND is_deleted = 0 ORDER BY trend_date DESC")
    List<EmotionTrend> findNeedingFollowUp(@Param("userId") Long userId);

    @Select("SELECT trend_indicator, COUNT(*) as cnt FROM emotion_trend WHERE user_id = #{userId} AND is_deleted = 0 GROUP BY trend_indicator")
    List<org.apache.ibatis.session.ResultContext<?>> getTrendDistribution(@Param("userId") Long userId);

    @Select("SELECT AVG(avg_depression_score) FROM emotion_trend WHERE user_id = #{userId} AND trend_date >= #{startDate} AND is_deleted = 0")
    Double getAvgDepressionScoreInPeriod(
            @Param("userId") Long userId,
            @Param("startDate") LocalDate startDate);
}
