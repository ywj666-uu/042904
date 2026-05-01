package com.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

@Data
@TableName("family_connection")
public class FamilyConnection {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long guardianUserId;

    private Long elderUserId;

    private String relationType;

    private String relationName;

    private String connectionStatus;

    private LocalDateTime connectedAt;

    private LocalDateTime lastViewedAt;

    private Integer viewCount;

    private Boolean canViewEmotionData;

    private Boolean canReceiveAlerts;

    private String notificationPreferences;

    private String note;

    private Boolean isPrimaryGuardian;

    private LocalDateTime confirmedAt;

    private String confirmationCode;

    private String extraData;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Boolean isDeleted;

    @TableField(exist = false)
    private Map<String, Object> extra;

    public enum RelationType {
        SON("son", "儿子"),
        DAUGHTER("daughter", "女儿"),
        SON_IN_LAW("son_in_law", "女婿"),
        DAUGHTER_IN_LAW("daughter_in_law", "儿媳"),
        GRANDSON("grandson", "孙子"),
        GRANDDAUGHTER("granddaughter", "孙女"),
        NEPHEW("nephew", "侄子"),
        NIECE("niece", "侄女"),
        OTHER_RELATIVE("other_relative", "其他亲属"),
        FRIEND("friend", "朋友"),
        NEIGHBOR("neighbor", "邻居"),
        CARE_WORKER("care_worker", "护工"),
        OTHER("other", "其他");

        private final String code;
        private final String name;

        RelationType(String code, String name) {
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

    public enum ConnectionStatus {
        PENDING("pending", "待确认"),
        ACTIVE("active", "已激活"),
        SUSPENDED("suspended", "已暂停"),
        DECLINED("declined", "已拒绝"),
        REMOVED("removed", "已移除");

        private final String code;
        private final String name;

        ConnectionStatus(String code, String name) {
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
