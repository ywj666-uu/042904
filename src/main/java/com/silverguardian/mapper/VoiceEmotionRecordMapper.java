package com.silverguardian.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.silverguardian.entity.VoiceEmotionRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface VoiceEmotionRecordMapper extends BaseMapper<VoiceEmotionRecord> {

    @Select("SELECT * FROM voice_emotion_record WHERE user_id = #{userId} AND is_deleted = 0 ORDER BY created_at DESC")
    List<VoiceEmotionRecord> findByUserId(@Param("userId") Long userId);

    @Select("SELECT * FROM voice_emotion_record WHERE user_id = #{userId} AND created_at >= #{startTime} AND is_deleted = 0 ORDER BY created_at")
    List<VoiceEmotionRecord> findByUserIdAndTimeRange(
            @Param("userId") Long userId,
            @Param("startTime") LocalDateTime startTime);

    @Select("SELECT * FROM voice_emotion_record WHERE user_id = #{userId} AND primary_emotion = #{emotion} AND is_deleted = 0 ORDER BY created_at DESC")
    List<VoiceEmotionRecord> findByUserIdAndEmotion(
            @Param("userId") Long userId,
            @Param("emotion") String emotion);

    @Select("SELECT * FROM voice_emotion_record WHERE user_id = #{userId} AND need_alert = 1 AND is_deleted = 0 ORDER BY created_at DESC")
    List<VoiceEmotionRecord> findAlertsByUserId(@Param("userId") Long userId);

    @Select("SELECT * FROM voice_emotion_record WHERE user_id = #{userId} AND need_alert = 1 AND alert_sent = 0 AND is_deleted = 0 ORDER BY created_at")
    List<VoiceEmotionRecord> findUnsentAlertsByUserId(@Param("userId") Long userId);

    @Select("SELECT * FROM voice_emotion_record WHERE user_id = #{userId} AND created_at >= #{startDate} AND created_at < #{endDate} AND is_deleted = 0 ORDER BY created_at")
    List<VoiceEmotionRecord> findByUserIdAndDateRange(
            @Param("userId") Long userId,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);

    @Select("SELECT COUNT(*) FROM voice_emotion_record WHERE user_id = #{userId} AND is_deleted = 0")
    Integer countByUserId(@Param("userId") Long userId);

    @Select("SELECT COUNT(*) FROM voice_emotion_record WHERE user_id = #{userId} AND need_alert = 1 AND is_deleted = 0")
    Integer countAlertsByUserId(@Param("userId") Long userId);

    @Select("SELECT AVG(depression_score) FROM voice_emotion_record WHERE user_id = #{userId} AND created_at >= #{startDate} AND is_deleted = 0 AND depression_score IS NOT NULL")
    Double getAvgDepressionScore(
            @Param("userId") Long userId,
            @Param("startDate") LocalDateTime startDate);

    @Select("SELECT AVG(anxiety_score) FROM voice_emotion_record WHERE user_id = #{userId} AND created_at >= #{startDate} AND is_deleted = 0 AND anxiety_score IS NOT NULL")
    Double getAvgAnxietyScore(
            @Param("userId") Long userId,
            @Param("startDate") LocalDateTime startDate);
}
