package com.yinfa.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("dialect_config")
public class DialectConfig {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String dialectCode;

    private String dialectName;

    private String region;

    private String asrModel;

    private String languageCode;

    private String description;

    private Integer sortOrder;

    private Integer status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic
    private Integer isDeleted;
}
