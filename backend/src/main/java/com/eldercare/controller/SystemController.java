package com.eldercare.controller;

import com.eldercare.common.ApiResponse;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/system")
public class SystemController {
    private final JdbcTemplate jdbcTemplate;
    private final StringRedisTemplate redisTemplate;

    public SystemController(JdbcTemplate jdbcTemplate, StringRedisTemplate redisTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        this.redisTemplate = redisTemplate;
    }

    @GetMapping("/ping")
    public ApiResponse<Map<String, Object>> ping() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("service", "eldercare-backend");
        info.put("mysql", checkMysql());
        info.put("redis", checkRedis());
        return ApiResponse.ok(info);
    }

    private String checkMysql() {
        try {
            return "UP:" + jdbcTemplate.queryForObject("SELECT VERSION()", String.class);
        } catch (DataAccessException ex) {
            return "DOWN:" + ex.getMostSpecificCause().getMessage();
        }
    }

    private String checkRedis() {
        try {
            return "UP:" + redisTemplate.getConnectionFactory().getConnection().ping();
        } catch (Exception ex) {
            return "DOWN:" + ex.getMessage();
        }
    }
}
