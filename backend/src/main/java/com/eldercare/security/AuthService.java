package com.eldercare.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.security.MessageDigest;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 登录、JWT/Refresh 轮换、租户状态校验与演示租户登录。 */
@Service
public class AuthService {
    private static final String REFRESH_PREFIX = "eldercare:auth:refresh:";
    private static final String DEMO_TENANT = "T-DEMO-001";

    private final JdbcTemplate jdbc;
    private final StringRedisTemplate redis;
    private final JwtService jwt;
    private final long refreshTtlSeconds;
    private final String demoAdminToken;

    public AuthService(JdbcTemplate jdbc, StringRedisTemplate redis, JwtService jwt,
                       @Value("${app.security.refresh-token-ttl-seconds:604800}") long refreshTtlSeconds,
                       @Value("${app.security.demo-admin-token:}") String demoAdminToken) {
        this.jdbc = jdbc;
        this.redis = redis;
        this.jwt = jwt;
        this.refreshTtlSeconds = refreshTtlSeconds;
        this.demoAdminToken = demoAdminToken;
    }

    public Map<String, Object> login(String username, String password) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT tenant_id, username, password_hash, role, status FROM sys_account WHERE username = ?", username);
        if (rows.isEmpty()) throw new AuthRejected(401, "账号或密码错误");
        Map<String, Object> row = rows.get(0);
        if (!"ACTIVE".equals(row.get("status"))) throw new AuthRejected(403, "账号已停用");
        if (!PasswordHasher.verify(password, (String) row.get("password_hash"))) {
            throw new AuthRejected(401, "账号或密码错误");
        }
        String tenantId = (String) row.get("tenant_id");
        if (!isTenantActive(tenantId)) throw new AuthRejected(403, "租户已停用或不存在");
        return issuePair(tenantId, username, (String) row.get("role"));
    }

    /** 仅供 H5 / 模拟器自动登录演示租户使用；演示账号无平台权限、无跨租户权限。 */
    public Map<String, Object> demoLogin() {
        return login("demo", "ElderDemo@2026");
    }

    public Map<String, Object> refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) throw new AuthRejected(401, "缺少 refresh token");
        String key = REFRESH_PREFIX + JwtService.sha256(refreshToken);
        String value = redis.opsForValue().get(key);
        if (value == null) throw new AuthRejected(401, "refresh token 无效或已过期");
        String[] parts = value.split("\\|", -1);
        if (parts.length != 3) throw new AuthRejected(401, "refresh token 格式错误");
        String tenantId = parts[0], username = parts[1], role = parts[2];
        if (!isTenantActive(tenantId)) throw new AuthRejected(403, "租户已停用或不存在");
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT role, status FROM sys_account WHERE username = ? AND tenant_id = ?", username, tenantId);
        if (rows.isEmpty() || !"ACTIVE".equals(rows.get(0).get("status"))) {
            throw new AuthRejected(401, "账号已停用");
        }
        // 轮换：旧 refresh token 立即作废
        redis.delete(key);
        return issuePair(tenantId, username, (String) rows.get(0).get("role"));
    }

    public void logout(String refreshToken) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            redis.delete(REFRESH_PREFIX + JwtService.sha256(refreshToken));
        }
    }

    public java.util.List<String> accountStatus(String username, String tenantId) {
        return jdbc.queryForList(
                "SELECT status FROM sys_account WHERE username = ? AND tenant_id = ?", String.class, username, tenantId);
    }

    public java.util.Set<String> refreshKeysByTenant(String tenantId) {
        java.util.Set<String> matched = new java.util.LinkedHashSet<>();
        try (var cursor = redis.scan(org.springframework.data.redis.core.ScanOptions.scanOptions()
                .match(REFRESH_PREFIX + "*").count(200).build())) {
            while (cursor.hasNext()) {
                String key = cursor.next();
                String value = redis.opsForValue().get(key);
                if (value != null && value.startsWith(tenantId + "|")) matched.add(key);
            }
        }
        return matched;
    }

    public void deleteRefreshKeys(java.util.Set<String> keys) {
        if (!keys.isEmpty()) redis.delete(keys);
    }

    public boolean isTenantActive(String tenantId) {
        if (tenantId == null || !tenantId.matches("[A-Za-z0-9_-]{1,32}")) return false;
        List<String> statuses = jdbc.queryForList(
                "SELECT status FROM sys_tenant WHERE tenant_id = ?", String.class, tenantId);
        return statuses.size() == 1 && "ACTIVE".equals(statuses.get(0));
    }

    public boolean isDemoTenant(String tenantId) {
        List<Integer> flags = jdbc.queryForList(
                "SELECT is_demo FROM sys_tenant WHERE tenant_id = ?", Integer.class, tenantId);
        return !flags.isEmpty() && flags.get(0) != null && flags.get(0) == 1;
    }

    public boolean matchesDemoAdminToken(String candidate) {
        return demoAdminToken != null && !demoAdminToken.isBlank()
                && MessageDigest.isEqual(demoAdminToken.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                        candidate == null ? new byte[0] : candidate.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    public String defaultTenant() {
        return DEMO_TENANT;
    }

    private Map<String, Object> issuePair(String tenantId, String username, String role) {
        String access = jwt.issueAccessToken(tenantId, username, role);
        String refresh = JwtService.newRefreshToken();
        redis.opsForValue().set(REFRESH_PREFIX + JwtService.sha256(refresh),
                tenantId + "|" + username + "|" + role, Duration.ofSeconds(refreshTtlSeconds));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("tokenType", "Bearer");
        result.put("accessToken", access);
        result.put("refreshToken", refresh);
        result.put("expiresIn", refreshTtlSeconds);
        result.put("tenantId", tenantId);
        result.put("role", role);
        result.put("username", username);
        return result;
    }

    /** 由 Filter 直接抛出的认证/授权拒绝，不受 MyBatis 拦截器影响。 */
    public static class AuthRejected extends RuntimeException {
        private final int code;
        public AuthRejected(int code, String message) {
            super(message);
            this.code = code;
        }
        public int getCode() { return code; }
    }
}
