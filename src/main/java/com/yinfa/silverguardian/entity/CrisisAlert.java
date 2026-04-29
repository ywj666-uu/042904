package com.yinfa.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("crisis_alert")
public class CrisisAlert {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Integer alertType;

    private Integer alertLevel;

    private String triggerSource;

    private String description;

    private String emotionScores;

    private Integer isNotified;

    private LocalDateTime notifiedTime;

    private Integer isHandled;

    private Long handledBy;

    private LocalDateTime handledTime;

    private String handleRemark;

    private Integer status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableField(exist = false)
    private String userName;

    @TableField(exist = false)
    private String userPhone;

    @TableField(exist = false)
    private String handlerName;
}
