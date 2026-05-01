package com.yinfa.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("user_dialect")
public class UserDialect {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String dialectCode;

    private String dialectName;

    private Integer confidence;

    private Boolean isPrimary;

    private Boolean autoDetected;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
