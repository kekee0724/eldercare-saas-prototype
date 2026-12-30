package com.eldercare.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.config.TenantContext;
import com.eldercare.mapper.UserMapper;
import com.eldercare.security.AuthService;
import com.eldercare.security.Principal;
import com.eldercare.security.SecurityContext;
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
    private final AuthService authService;

    public SystemController(JdbcTemplate jdbcTemplate, StringRedisTemplate redisTemplate,
                            UserMapper userMapper, AuthService authService) {
        this.jdbcTemplate = jdbcTemplate;
        this.redisTemplate = redisTemplate;
        this.userMapper = userMapper;
        this.authService = authService;
    }

    @GetMapping("/ping")
    public ApiResponse<Map<String, Object>> ping() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("service", "eldercare-backend");
        info.put("mysql", checkMysql());
        info.put("redis", checkRedis());
        return ApiResponse.ok(info);
    }

    /** 健康检查：只读依赖状态，不输出任何凭据或版本细节以外的敏感信息。 */
    @GetMapping("/health")
    public ApiResponse<Map<String, Object>> health() {
        Map<String, Object> info = new LinkedHashMap<>();
        boolean mysql = checkMysql().startsWith("UP:");
        boolean redis = checkRedis().startsWith("UP:");
        info.put("status", mysql && redis ? "UP" : "DEGRADED");
        info.put("mysql", mysql ? "UP" : "DOWN");
        info.put("redis", redis ? "UP" : "DOWN");
        info.put("auth", "JWT+Refresh/RBAC enabled");
        info.put("tenantInterceptor", "MyBatis-Plus TenantLineInnerInterceptor");
        return ApiResponse.ok(info);
    }

    /** 当前认证租户下可见数据概览（经行级过滤），用于数据隔离校验。 */
    @GetMapping("/isolation-check")
    public ApiResponse<Map<String, Object>> isolationCheck() {
        String tenant = TenantContext.get();
        Principal principal = SecurityContext.get();
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("tenantId", tenant);
        info.put("principal", principal == null ? "anonymous" : principal.username());
        info.put("role", principal == null ? null : principal.role());
        info.put("tenantActive", authService.isTenantActive(tenant));
        info.put("demoTenant", authService.isDemoTenant(tenant));
        info.put("visibleUserCount", userMapper.list(null, null).size());
        info.put("visibleOrderCount", jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM service_order WHERE tenant_id = ?", Integer.class, tenant));
        info.put("visibleAuditCount", jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_audit_log WHERE tenant_id = ?", Integer.class, tenant));
        return ApiResponse.ok(info);
    }

    /** 租户隔离演示：当前请求头 X-Tenant-Id 对应的租户与可见用户数（经 MyBatis-Plus 行级过滤）。 */
    @GetMapping("/tenant")
    public ApiResponse<Map<String, Object>> tenant() {
        String tenant = TenantContext.get();
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("tenantId", tenant);
        info.put("interceptor", "MyBatis-Plus TenantLineInnerInterceptor");
        info.put("visibleUserCount", userMapper.list(null, null).size());
        info.put("visibleUsers", userMapper.list(null, null).stream().map(u -> u.getName()).toList());
        info.put("note", "租户来自已认证 JWT，不接受客户端 X-Tenant-Id 覆盖");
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
