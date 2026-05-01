package com.silverguardian.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.silverguardian.entity.EmotionSimulation;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface EmotionSimulationMapper extends BaseMapper<EmotionSimulation> {

    @Select("SELECT * FROM emotion_simulation WHERE elder_user_id = #{elderUserId} AND is_deleted = 0 ORDER BY created_at DESC")
    List<EmotionSimulation> findByElderUserId(@Param("elderUserId") Long elderUserId);

    @Select("SELECT * FROM emotion_simulation WHERE guardian_user_id = #{guardianUserId} AND is_deleted = 0 ORDER BY created_at DESC")
    List<EmotionSimulation> findByGuardianUserId(@Param("guardianUserId") Long guardianUserId);

    @Select("SELECT * FROM emotion_simulation WHERE elder_user_id = #{elderUserId} AND scenario_type = #{scenarioType} AND is_deleted = 0 ORDER BY created_at DESC")
    List<EmotionSimulation> findByElderAndScenario(
            @Param("elderUserId") Long elderUserId,
            @Param("scenarioType") String scenarioType);

    @Select("SELECT * FROM emotion_simulation WHERE elder_user_id = #{elderUserId} AND is_favorite = 1 AND is_deleted = 0 ORDER BY created_at DESC")
    List<EmotionSimulation> findFavoritesByElderUserId(@Param("elderUserId") Long elderUserId);

    @Select("SELECT DISTINCT scenario_type FROM emotion_simulation WHERE elder_user_id = #{elderUserId} AND is_deleted = 0")
    List<String> findScenarioTypesByElderUserId(@Param("elderUserId") Long elderUserId);
}
