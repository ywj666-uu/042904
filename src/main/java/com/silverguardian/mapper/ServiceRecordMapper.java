package com.silverguardian.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.silverguardian.entity.ServiceRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ServiceRecordMapper extends BaseMapper<ServiceRecord> {

    @Select("SELECT * FROM service_record WHERE provider_id = #{userId} AND is_deleted = 0 ORDER BY created_at DESC")
    List<ServiceRecord> findByProviderId(@Param("userId") Long userId);

    @Select("SELECT * FROM service_record WHERE receiver_id = #{userId} AND is_deleted = 0 ORDER BY created_at DESC")
    List<ServiceRecord> findByReceiverId(@Param("userId") Long userId);

    @Select("SELECT * FROM service_record WHERE (provider_id = #{userId} OR receiver_id = #{userId}) AND is_deleted = 0 ORDER BY created_at DESC")
    List<ServiceRecord> findByUserId(@Param("userId") Long userId);

    @Select("SELECT * FROM service_record WHERE provider_id = #{userId} AND status = #{status} AND is_deleted = 0 ORDER BY created_at DESC")
    List<ServiceRecord> findByProviderAndStatus(
            @Param("userId") Long userId,
            @Param("status") String status);

    @Select("SELECT * FROM service_record WHERE receiver_id = #{userId} AND status = #{status} AND is_deleted = 0 ORDER BY created_at DESC")
    List<ServiceRecord> findByReceiverAndStatus(
            @Param("userId") Long userId,
            @Param("status") String status);

    @Select("SELECT COUNT(*) FROM service_record WHERE provider_id = #{userId} AND status = 'verified' AND is_deleted = 0")
    Integer countCompletedServicesByProvider(@Param("userId") Long userId);

    @Select("SELECT COUNT(*) FROM service_record WHERE receiver_id = #{userId} AND status = 'verified' AND is_deleted = 0")
    Integer countCompletedServicesByReceiver(@Param("userId") Long userId);

    @Select("SELECT AVG(provider_rating) FROM service_record WHERE provider_id = #{userId} AND provider_rating IS NOT NULL AND is_deleted = 0")
    Double getAverageProviderRating(@Param("userId") Long userId);

    @Select("SELECT AVG(receiver_rating) FROM service_record WHERE receiver_id = #{userId} AND receiver_rating IS NOT NULL AND is_deleted = 0")
    Double getAverageReceiverRating(@Param("userId") Long userId);

    @Select("SELECT * FROM service_record WHERE status = 'completed' AND is_deleted = 0 ORDER BY completed_at")
    List<ServiceRecord> findCompletedPendingVerification();
}
