package com.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@Data
@TableName("service_type")
public class ServiceType {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String typeCode;

    private String typeName;

    private String category;

    private String categoryName;

    private String description;

    private String icon;

    private BigDecimal defaultHoursPerUnit;

    private String unit;

    private Integer sortOrder;

    private Boolean isActive;

    private Boolean requiresVerification;

    private String extraData;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Boolean isDeleted;

    @TableField(exist = false)
    private Map<String, Object> extra;

    public enum ServiceCategory {
        CARE("care", "生活照料"),
        MEDICAL("medical", "医疗陪护"),
        SOCIAL("social", "社交陪伴"),
        HOUSEKEEPING("housekeeping", "家务帮助"),
        TRANSPORT("transport", "出行陪同"),
        TECHNOLOGY("technology", "科技帮助"),
        COOKING("cooking", "烹饪送餐"),
        GARDENING("gardening", "园艺帮助"),
        REPAIR("repair", "维修服务"),
        EDUCATION("education", "教学指导"),
        OTHER("other", "其他服务");

        private final String code;
        private final String name;

        ServiceCategory(String code, String name) {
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
