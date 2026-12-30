package com.eldercare.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.config.TenantContext;
import com.eldercare.mapper.UserMapper;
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
    private final UserMapper userMapper;

    public SystemController(JdbcTemplate jdbcTemplate, StringRedisTemplate redisTemplate, UserMapper userMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.redisTemplate = redisTemplate;
        this.userMapper = userMapper;
    }

    @GetMapping("/ping")
    public ApiResponse<Map<String, Object>> ping() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("service", "eldercare-backend");
        info.put("mysql", checkMysql());
        info.put("redis", checkRedis());
        return ApiResponse.ok(info);
    }

    /** 租户隔离演示：当前请求头 X-Tenant-Id 对应的租户与可见用户数（经 MyBatis-Plus 行级过滤）。 */
    @GetMapping("/tenant")
    public ApiResponse<Map<String, Object>> tenant() {
        String tenant = TenantContext.get();
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("tenantId", tenant);
        info.put("header", "X-Tenant-Id");
        info.put("interceptor", "MyBatis-Plus TenantLineInnerInterceptor");
        info.put("visibleUserCount", userMapper.list(null, null).size());
        info.put("visibleUsers", userMapper.list(null, null).stream().map(u -> u.getName()).toList());
        info.put("note", "单租户 seed=T-DEMO-001；切换 X-Tenant-Id 可验证行级隔离，非生产鉴权");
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
