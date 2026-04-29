package com.silverguardian.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.silverguardian.entity.TimeBankAccount;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.util.Optional;

@Mapper
public interface TimeBankAccountMapper extends BaseMapper<TimeBankAccount> {

    @Select("SELECT * FROM time_bank_account WHERE user_id = #{userId} AND is_deleted = 0")
    Optional<TimeBankAccount> findByUserId(@Param("userId") Long userId);

    @Select("SELECT * FROM time_bank_account WHERE account_address = #{address} AND is_deleted = 0")
    Optional<TimeBankAccount> findByAddress(@Param("address") String address);

    @Update("UPDATE time_bank_account SET balance_hours = balance_hours + #{amount}, total_earned_hours = total_earned_hours + #{amount}, total_transactions = total_transactions + 1, last_transaction_at = NOW() WHERE id = #{accountId}")
    int addHours(@Param("accountId") Long accountId, @Param("amount") BigDecimal amount);

    @Update("UPDATE time_bank_account SET balance_hours = balance_hours - #{amount}, total_spent_hours = total_spent_hours + #{amount}, total_transactions = total_transactions + 1, last_transaction_at = NOW() WHERE id = #{accountId} AND balance_hours >= #{amount}")
    int subtractHours(@Param("accountId") Long accountId, @Param("amount") BigDecimal amount);

    @Update("UPDATE time_bank_account SET balance_hours = balance_hours + #{amount}, total_donated_hours = total_donated_hours + #{amount}, total_transactions = total_transactions + 1, last_transaction_at = NOW() WHERE id = #{accountId}")
    int addDonationHours(@Param("accountId") Long accountId, @Param("amount") BigDecimal amount);

    @Update("UPDATE time_bank_account SET total_services_provided = total_services_provided + 1 WHERE id = #{accountId}")
    int incrementServicesProvided(@Param("accountId") Long accountId);

    @Update("UPDATE time_bank_account SET total_services_received = total_services_received + 1 WHERE id = #{accountId}")
    int incrementServicesReceived(@Param("accountId") Long accountId);

    @Update("UPDATE time_bank_account SET trust_score = trust_score + #{delta} WHERE id = #{accountId}")
    int updateTrustScore(@Param("accountId") Long accountId, @Param("delta") Integer delta);

    @Select("SELECT balance_hours FROM time_bank_account WHERE user_id = #{userId} AND is_deleted = 0")
    BigDecimal getBalanceByUserId(@Param("userId") Long userId);
}
