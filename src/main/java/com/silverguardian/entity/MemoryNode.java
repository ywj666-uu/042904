package com.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

@Data
@TableName("memory_node")
public class MemoryNode {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String nodeType;

    private String content;

    private String summary;

    private Integer decade;

    private Integer yearStart;

    private Integer yearEnd;

    private String location;

    private String emotionTag;

    private Float emotionIntensity;

    private String keywords;

    private String relatedPeople;

    private Long parentNodeId;

    private Float confidence;

    private String source;

    private String extraData;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    private Long createdBy;

    @TableLogic
    private Boolean isDeleted;

    @TableField(exist = false)
    private Map<String, Object> extra;

    @TableField(exist = false)
    private java.util.List<MemoryNode> childNodes;
}
