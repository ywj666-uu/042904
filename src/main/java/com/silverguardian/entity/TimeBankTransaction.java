package com.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@Data
@TableName("time_bank_transaction")
public class TimeBankTransaction {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String transactionHash;

    private Long blockId;

    private Integer blockIndex;

    private String transactionType;

    private String transactionTypeName;

    private Long fromAccountId;

    private Long fromUserId;

    private String fromAddress;

    private Long toAccountId;

    private Long toUserId;

    private String toAddress;

    private BigDecimal amountHours;

    private BigDecimal feeHours;

    private String description;

    private String referenceType;

    private Long referenceId;

    private String serviceRecordId;

    private String previousHash;

    private String merkleRoot;

    private Integer nonce;

    private Integer version;

    private String status;

    private LocalDateTime timestamp;

    private String signature;

    private String extraData;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Boolean isDeleted;

    @TableField(exist = false)
    private Map<String, Object> extra;

    public enum TransactionType {
        SERVICE_PAYMENT("service_payment", "服务结算"),
        SERVICE_REFUND("service_refund", "服务退款"),
        DONATION("donation", "捐赠"),
        TRANSFER("transfer", "转账"),
        EXCHANGE("exchange", "兑换"),
        BONUS("bonus", "奖励"),
        PENALTY("penalty", "罚款"),
        SYSTEM_CREDIT("system_credit", "系统入账"),
        SYSTEM_DEBIT("system_debit", "系统出账");

        private final String code;
        private final String name;

        TransactionType(String code, String name) {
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

    public enum TransactionStatus {
        PENDING("pending", "待确认"),
        CONFIRMED("confirmed", "已确认"),
        IN_BLOCK("in_block", "已入块"),
        MINED("mined", "已挖矿"),
        REJECTED("rejected", "已拒绝"),
        CANCELLED("cancelled", "已取消");

        private final String code;
        private final String name;

        TransactionStatus(String code, String name) {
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
