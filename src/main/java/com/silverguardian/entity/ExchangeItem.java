package com.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@Data
@TableName("exchange_item")
public class ExchangeItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String itemCode;

    private String itemName;

    private String category;

    private String categoryName;

    private String description;

    private String imageUrl;

    private String imageUrls;

    private BigDecimal costHours;

    private BigDecimal originalCostHours;

    private Integer stock;

    private Integer totalStock;

    private Integer exchangeLimit;

    private Integer dailyLimit;

    private Integer monthlyLimit;

    private Integer sortOrder;

    private String status;

    private LocalDateTime validFrom;

    private LocalDateTime validTo;

    private String provider;

    private String terms;

    private String extraData;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Boolean isDeleted;

    @TableField(exist = false)
    private Map<String, Object> extra;

    public enum ItemStatus {
        ACTIVE("active", "可兑换"),
        INACTIVE("inactive", "不可兑换"),
        OUT_OF_STOCK("out_of_stock", "已售罄"),
        EXPIRED("expired", "已过期"),
        COMING_SOON("coming_soon", "即将上架");

        private final String code;
        private final String name;

        ItemStatus(String code, String name) {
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

    public enum ItemCategory {
        CARE_SERVICE("care_service", "照护服务"),
        HEALTH_CHECK("health_check", "健康检查"),
        HOME_SERVICE("home_service", "家政服务"),
        TRANSPORT_SERVICE("transport_service", "出行服务"),
        TECHNOLOGY_HELP("technology_help", "科技帮助"),
        MEAL_VOUCHER("meal_voucher", "餐饮券"),
        ENTERTAINMENT("entertainment", "娱乐活动"),
        EDUCATION("education", "教育培训"),
        GIFT("gift", "礼品"),
        DONATION("donation", "捐赠");

        private final String code;
        private final String name;

        ItemCategory(String code, String name) {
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
