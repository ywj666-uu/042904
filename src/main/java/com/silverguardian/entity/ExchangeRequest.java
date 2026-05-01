package com.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@Data
@TableName("exchange_request")
public class ExchangeRequest {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String requestCode;

    private Long userId;

    private Long itemId;

    private String itemCode;

    private String itemName;

    private Integer quantity;

    private BigDecimal costHours;

    private BigDecimal totalCostHours;

    private String status;

    private String rejectReason;

    private LocalDateTime confirmedAt;

    private Long confirmedBy;

    private LocalDateTime deliveredAt;

    private String deliveryNotes;

    private String transactionHash;

    private Long blockId;

    private String recipientName;

    private String recipientPhone;

    private String deliveryAddress;

    private String extraData;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Boolean isDeleted;

    @TableField(exist = false)
    private Map<String, Object> extra;

    public enum ExchangeStatus {
        PENDING("pending", "待审核"),
        APPROVED("approved", "已批准"),
        REJECTED("rejected", "已拒绝"),
        DELIVERING("delivering", "配送中"),
        COMPLETED("completed", "已完成"),
        CANCELLED("cancelled", "已取消");

        private final String code;
        private final String name;

        ExchangeStatus(String code, String name) {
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
