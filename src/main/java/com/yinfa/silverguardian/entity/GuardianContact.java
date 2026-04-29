package com.yinfa.silverguardian.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("guardian_contact")
public class GuardianContact {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String guardianName;

    private String guardianPhone;

    private String guardianRelation;

    private Integer isPrimary;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic
    private Integer isDeleted;
}
