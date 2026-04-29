package com.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("memory_edge")
public class MemoryEdge {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long sourceNodeId;

    private Long targetNodeId;

    private String relationType;

    private String relationName;

    private Float weight;

    private String description;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    private Boolean isDeleted;

    public enum RelationType {
        BELONGS_TO("belongs_to", "属于"),
        HAPPENED_AFTER("happened_after", "发生在...之后"),
        CAUSED("caused", "导致"),
        ASSOCIATED_WITH("associated_with", "关联"),
        PART_OF("part_of", "是...的一部分"),
        SAME_EVENT("same_event", "同一事件"),
        FAMILY("family", "家庭关系"),
        FRIEND("friend", "朋友关系"),
        COLLEAGUE("colleague", "同事关系"),
        LOCATED_AT("located_at", "位于"),
        OCCURRED_IN("occurred_in", "发生在"),
        INVOLVED("involved", "参与");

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
}
