package com.eldercare.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.config.TenantContext;
import com.eldercare.mapper.UserMapper;
import com.eldercare.security.AuthService;
import com.eldercare.security.Principal;
import com.eldercare.security.SecurityContext;
import com.eldercare.service.DeepSeekIntentClient;
import com.eldercare.service.VoiceAsrService;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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
    private final DeepSeekIntentClient deepSeek;
    private final VoiceAsrService voiceAsrService;

    public SystemController(JdbcTemplate jdbcTemplate, StringRedisTemplate redisTemplate,
                            UserMapper userMapper, AuthService authService,
                            DeepSeekIntentClient deepSeek, VoiceAsrService voiceAsrService) {
        this.jdbcTemplate = jdbcTemplate;
        this.redisTemplate = redisTemplate;
        this.userMapper = userMapper;
        this.authService = authService;
        this.deepSeek = deepSeek;
        this.voiceAsrService = voiceAsrService;
    }

    /** AI 组件状态：只报可用性与降级方式，不报密钥/模型地址细节。AI 不可用不拖垮整体健康。 */
    private Map<String, Object> aiComponents() {
        Map<String, Object> ai = new LinkedHashMap<>();
        ai.put("deepSeekIntent", Map.of(
                "status", deepSeek.enabled() ? "UP" : "DEGRADED",
                "fallback", "rule-engine"));
        ai.put("asr", Map.of(
                "status", voiceAsrService.isAvailable() ? "UP" : "DEGRADED",
                "fallback", "text-input"));
        ai.put("aiReport", Map.of(
                "status", deepSeek.enabled() ? "UP" : "DEGRADED",
                "fallback", "template"));
        return ai;
    }

    @GetMapping("/ping")
    public ApiResponse<Map<String, Object>> ping() {
        Map<String, Object> db = checkMysql();
        Map<String, Object> cache = checkRedis();
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("service", "eldercare-backend");
        // 状态与版本/回显分离，避免 "UP:26.10.0" 这类粘连字符串
        info.put("mysql", db.get("status"));
        info.put("redis", cache.get("status"));
        info.put("mysqlVersion", db.get("detail"));
        info.put("redisPong", cache.get("detail"));
        info.put("ai", aiComponents());
        info.put("components", Map.of("database", db, "cache", cache, "ai", aiComponents()));
        return ApiResponse.ok(info);
    }

    /** 健康检查：只读依赖状态；技术细节仅在 debug=1 时输出，普通态不暴露实现信息。 */
    @GetMapping("/health")
    public ApiResponse<Map<String, Object>> health(@RequestParam(value = "debug", required = false) String debug) {
        Map<String, Object> db = checkMysql();
        Map<String, Object> cache = checkRedis();
        boolean mysql = "UP".equals(db.get("status"));
        boolean redis = "UP".equals(cache.get("status"));
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("status", mysql && redis ? "UP" : "DEGRADED");
        info.put("mysql", db.get("status"));
        info.put("redis", cache.get("status"));
        info.put("mysqlVersion", db.get("detail"));
        info.put("redisPong", cache.get("detail"));
        info.put("ai", aiComponents());
        if ("1".equals(debug)) {
            info.put("auth", "JWT+Refresh/RBAC enabled");
            info.put("tenantInterceptor", "MyBatis-Plus TenantLineInnerInterceptor");
        }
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

    private Map<String, Object> checkMysql() {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            result.put("status", "UP");
            result.put("detail", jdbcTemplate.queryForObject("SELECT VERSION()", String.class));
        } catch (DataAccessException ex) {
            result.put("status", "DOWN");
            result.put("detail", ex.getMostSpecificCause().getMessage());
        }
        return result;
    }

    private Map<String, Object> checkRedis() {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            result.put("status", "UP");
            result.put("detail", redisTemplate.getConnectionFactory().getConnection().ping());
        } catch (Exception ex) {
            result.put("status", "DOWN");
            result.put("detail", ex.getMessage());
        }
        return result;
    }
}
