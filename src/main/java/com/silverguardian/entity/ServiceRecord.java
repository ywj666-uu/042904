package com.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@Data
@TableName("service_record")
public class ServiceRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String serviceCode;

    private Long providerId;

    private Long receiverId;

    private String serviceType;

    private String serviceTypeName;

    private String title;

    private String description;

    private LocalDateTime scheduledAt;

    private LocalDateTime startedAt;

    private LocalDateTime completedAt;

    private BigDecimal actualHours;

    private BigDecimal agreedHours;

    private String location;

    private String address;

    private Double latitude;

    private Double longitude;

    private String status;

    private String providerNotes;

    private String receiverNotes;

    private Integer providerRating;

    private String providerFeedback;

    private Integer receiverRating;

    private String receiverFeedback;

    private String rejectReason;

    private String cancellationReason;

    private Long cancelledBy;

    private LocalDateTime cancelledAt;

    private LocalDateTime verifiedAt;

    private Long verifiedBy;

    private String transactionHash;

    private Long blockId;

    private String extraData;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Boolean isDeleted;

    @TableField(exist = false)
    private Map<String, Object> extra;

    public enum ServiceStatus {
        PENDING("pending", "待确认"),
        SCHEDULED("scheduled", "已预约"),
        IN_PROGRESS("in_progress", "进行中"),
        COMPLETED("completed", "已完成"),
        VERIFIED("verified", "已验证"),
        PAID("paid", "已结算"),
        CANCELLED("cancelled", "已取消"),
        REJECTED("rejected", "已拒绝"),
        DISPUTED("disputed", "有争议");

        private final String code;
        private final String name;

        ServiceStatus(String code, String name) {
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
