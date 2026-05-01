package com.yinfa.silverguardian.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;

@Data
public class GuardianContactDTO {

    @NotBlank(message = "监护人姓名不能为空")
    private String guardianName;

    @NotBlank(message = "监护人手机号不能为空")
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String guardianPhone;

    private String guardianRelation;

    private Integer isPrimary;
}
