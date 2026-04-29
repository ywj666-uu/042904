package com.silverguardian.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.silverguardian.entity.FamilyConnection;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Optional;

@Mapper
public interface FamilyConnectionMapper extends BaseMapper<FamilyConnection> {

    @Select("SELECT * FROM family_connection WHERE guardian_user_id = #{guardianUserId} AND is_deleted = 0")
    List<FamilyConnection> findByGuardianUserId(@Param("guardianUserId") Long guardianUserId);

    @Select("SELECT * FROM family_connection WHERE elder_user_id = #{elderUserId} AND is_deleted = 0")
    List<FamilyConnection> findByElderUserId(@Param("elderUserId") Long elderUserId);

    @Select("SELECT * FROM family_connection WHERE guardian_user_id = #{guardianUserId} AND elder_user_id = #{elderUserId} AND is_deleted = 0")
    Optional<FamilyConnection> findByGuardianAndElder(
            @Param("guardianUserId") Long guardianUserId,
            @Param("elderUserId") Long elderUserId);

    @Select("SELECT * FROM family_connection WHERE guardian_user_id = #{guardianUserId} AND connection_status = 'active' AND is_deleted = 0")
    List<FamilyConnection> findActiveByGuardianUserId(@Param("guardianUserId") Long guardianUserId);

    @Select("SELECT * FROM family_connection WHERE confirmation_code = #{code} AND is_deleted = 0")
    Optional<FamilyConnection> findByConfirmationCode(@Param("code") String code);

    @Select("SELECT COUNT(*) FROM family_connection WHERE elder_user_id = #{elderUserId} AND is_primary_guardian = 1 AND is_deleted = 0")
    Integer countPrimaryGuardians(@Param("elderUserId") Long elderUserId);
}
