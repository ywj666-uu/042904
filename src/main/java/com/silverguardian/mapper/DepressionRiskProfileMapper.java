package com.silverguardian.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.silverguardian.entity.DepressionRiskProfile;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Mapper
public interface DepressionRiskProfileMapper extends BaseMapper<DepressionRiskProfile> {

    @Select("SELECT * FROM depression_risk_profile WHERE user_id = #{userId} AND is_deleted = 0 ORDER BY profile_date DESC")
    List<DepressionRiskProfile> findByUserId(@Param("userId") Long userId);

    @Select("SELECT * FROM depression_risk_profile WHERE user_id = #{userId} AND profile_date = #{date} AND is_deleted = 0")
    Optional<DepressionRiskProfile> findByUserIdAndDate(
            @Param("userId") Long userId,
            @Param("date") LocalDate date);

    @Select("SELECT * FROM depression_risk_profile WHERE user_id = #{userId} AND risk_level = #{riskLevel} AND is_deleted = 0 ORDER BY profile_date DESC")
    List<DepressionRiskProfile> findByUserIdAndRiskLevel(
            @Param("userId") Long userId,
            @Param("riskLevel") String riskLevel);

    @Select("SELECT * FROM depression_risk_profile WHERE user_id = #{userId} AND guardian_notified = 0 AND is_deleted = 0 ORDER BY profile_date DESC")
    List<DepressionRiskProfile> findUnnotifiedByUserId(@Param("userId") Long userId);

    @Select("SELECT * FROM depression_risk_profile WHERE user_id = #{userId} AND profile_date BETWEEN #{startDate} AND #{endDate} AND is_deleted = 0 ORDER BY profile_date")
    List<DepressionRiskProfile> findByUserIdAndDateRange(
            @Param("userId") Long userId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    @Select("SELECT risk_level, COUNT(*) as cnt FROM depression_risk_profile WHERE user_id = #{userId} AND is_deleted = 0 GROUP BY risk_level")
    List<org.apache.ibatis.session.ResultContext<?>> getRiskLevelDistribution(@Param("userId") Long userId);
}
