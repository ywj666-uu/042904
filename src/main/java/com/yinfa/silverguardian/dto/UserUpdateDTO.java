package com.yinfa.silverguardian.dto;

import lombok.Data;

@Data
public class UserUpdateDTO {

    private String nickname;

    private String avatar;

    private Integer age;

    private Integer gender;

    private String address;

    private String phone;

    private String email;
}
