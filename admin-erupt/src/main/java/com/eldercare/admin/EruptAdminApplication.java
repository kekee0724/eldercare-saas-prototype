package com.eldercare.admin;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import xyz.erupt.core.annotation.EruptScan;

/**
 * Erupt 2.5.0 管理后台入口：提供管理端 CRUD / 权限 / 用户体系。
 * 业务侧 REST API（用户/订单/健康/预约/护理任务/语音意图）由 backend 模块
 * 以 Spring Boot 3.5 + MyBatis 实现，不引入 JPA/Hibernate。
 */
@EruptScan
@EntityScan
@SpringBootApplication
public class EruptAdminApplication {

    public static void main(String[] args) {
        SpringApplication.run(EruptAdminApplication.class, args);
    }
}
