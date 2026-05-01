package com.silverguardian.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.silverguardian.entity.EmotionalProfile;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Mapper
public interface EmotionalProfileMapper extends BaseMapper<EmotionalProfile> {

    @Select("SELECT * FROM emotional_profile WHERE user_id = #{userId} AND is_deleted = 0 ORDER BY profile_date DESC")
    List<EmotionalProfile> findByUserId(@Param("userId") Long userId);

    @Select("SELECT * FROM emotional_profile WHERE user_id = #{userId} AND profile_date = #{date} AND is_deleted = 0")
    Optional<EmotionalProfile> findByUserIdAndDate(
            @Param("userId") Long userId,
            @Param("date") LocalDate date);

    @Select("SELECT * FROM emotional_profile WHERE user_id = #{userId} AND profile_date BETWEEN #{startDate} AND #{endDate} AND is_deleted = 0 ORDER BY profile_date")
    List<EmotionalProfile> findByUserIdAndDateRange(
            @Param("userId") Long userId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    @Select("SELECT * FROM emotional_profile WHERE user_id = #{userId} AND is_deleted = 0 ORDER BY profile_date DESC LIMIT 1")
    Optional<EmotionalProfile> findLatestByUserId(@Param("userId") Long userId);
}
