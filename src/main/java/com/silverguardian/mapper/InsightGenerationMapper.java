package com.silverguardian.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.silverguardian.entity.InsightGeneration;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface InsightGenerationMapper extends BaseMapper<InsightGeneration> {

    @Select("SELECT * FROM insight_generation WHERE elder_user_id = #{elderUserId} AND is_deleted = 0 ORDER BY insight_date DESC, priority DESC")
    List<InsightGeneration> findByElderUserId(@Param("elderUserId") Long elderUserId);

    @Select("SELECT * FROM insight_generation WHERE guardian_user_id = #{guardianUserId} AND is_deleted = 0 ORDER BY insight_date DESC, priority DESC")
    List<InsightGeneration> findByGuardianUserId(@Param("guardianUserId") Long guardianUserId);

    @Select("SELECT * FROM insight_generation WHERE elder_user_id = #{elderUserId} AND is_read = 0 AND is_deleted = 0 ORDER BY insight_date DESC, priority DESC")
    List<InsightGeneration> findUnreadByElderUserId(@Param("elderUserId") Long elderUserId);

    @Select("SELECT * FROM insight_generation WHERE guardian_user_id = #{guardianUserId} AND is_read = 0 AND is_deleted = 0 ORDER BY insight_date DESC, priority DESC")
    List<InsightGeneration> findUnreadByGuardianUserId(@Param("guardianUserId") Long guardianUserId);

    @Select("SELECT * FROM insight_generation WHERE elder_user_id = #{elderUserId} AND insight_date BETWEEN #{startDate} AND #{endDate} AND is_deleted = 0 ORDER BY insight_date DESC")
    List<InsightGeneration> findByElderAndDateRange(
            @Param("elderUserId") Long elderUserId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    @Select("SELECT * FROM insight_generation WHERE elder_user_id = #{elderUserId} AND insight_type = #{insightType} AND is_deleted = 0 ORDER BY insight_date DESC")
    List<InsightGeneration> findByElderAndType(
            @Param("elderUserId") Long elderUserId,
            @Param("insightType") String insightType);

    @Select("SELECT * FROM insight_generation WHERE elder_user_id = #{elderUserId} AND urgency = #{urgency} AND is_deleted = 0 ORDER BY insight_date DESC")
    List<InsightGeneration> findByElderAndUrgency(
            @Param("elderUserId") Long elderUserId,
            @Param("urgency") String urgency);

    @Select("SELECT COUNT(*) FROM insight_generation WHERE guardian_user_id = #{guardianUserId} AND is_read = 0 AND is_deleted = 0")
    Integer countUnreadByGuardianUserId(@Param("guardianUserId") Long guardianUserId);
}
