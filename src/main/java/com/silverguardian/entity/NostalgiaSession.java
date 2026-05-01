package com.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

@Data
@TableName("nostalgia_session")
public class NostalgiaSession {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String sessionType;

    private Integer targetDecade;

    private String focusTopic;

    private String status;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private Integer durationSeconds;

    private String openingPrompt;

    private String currentContext;

    private Integer turnsCount;

    private Float engagementScore;

    private Float emotionalDepth;

    private String emotionalJourney;

    private String memoryNodesDiscovered;

    private String edgeConnections;

    private String sessionSummary;

    private String nextRecommendedTopic;

    private String extraData;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Boolean isDeleted;

    @TableField(exist = false)
    private Map<String, Object> extra;

    public enum SessionStatus {
        PENDING("pending", "待开始"),
        ACTIVE("active", "进行中"),
        PAUSED("paused", "已暂停"),
        COMPLETED("completed", "已完成"),
        CANCELLED("cancelled", "已取消");

        private final String code;
        private final String name;

        SessionStatus(String code, String name) {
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

    public enum SessionType {
        AUTO_GUIDED("auto_guided", "AI自动引导"),
        TOPIC_BASED("topic_based", "主题引导"),
        DECADE_BASED("decade_based", "年代引导"),
        MEMORY_WALK("memory_walk", "记忆漫步"),
        FAMILY_TREE("family_tree", "家庭树探索"),
        LIFE_STORY("life_story", "人生故事");

        private final String code;
        private final String name;

        SessionType(String code, String name) {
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
