package com.yinfa.silverguardian;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.yinfa.silverguardian.mapper")
public class SilverGuardianApplication {

    public static void main(String[] args) {
        SpringApplication.run(SilverGuardianApplication.class, args);
    }
}
