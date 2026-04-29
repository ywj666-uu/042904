package com.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@Data
@TableName("time_bank_account")
public class TimeBankAccount {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String accountAddress;

    private BigDecimal balanceHours;

    private BigDecimal totalEarnedHours;

    private BigDecimal totalSpentHours;

    private BigDecimal totalDonatedHours;

    private Integer totalTransactions;

    private Integer totalServicesProvided;

    private Integer totalServicesReceived;

    private Integer trustScore;

    private String accountStatus;

    private LocalDateTime lastTransactionAt;

    private String extraData;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Boolean isDeleted;

    @TableField(exist = false)
    private Map<String, Object> extra;

    public enum AccountStatus {
        ACTIVE("active", "活跃"),
        SUSPENDED("suspended", "暂停"),
        CLOSED("closed", "已关闭"),
        PENDING_VERIFICATION("pending_verification", "待验证");

        private final String code;
        private final String name;

        AccountStatus(String code, String name) {
            this.code = code;
            this.name = name;
        }

        public String getCode() {
            return code;
        }

        public String getName() {
            return name;
        }
    }
}
