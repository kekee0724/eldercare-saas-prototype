package com.eldercare.security;

import com.eldercare.common.BusinessException;
import com.eldercare.service.SmsCodeService;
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
    /** 面向老人的停用提示：不暴露 IP、端口、状态码或技术栈。 */
    public static final String TENANT_DISABLED_MESSAGE = "这个服务站暂时停止服务了，请联系社区工作人员";

    private final JdbcTemplate jdbc;
    private final StringRedisTemplate redis;
    private final JwtService jwt;
    private final SmsCodeService smsCodeService;
    private final long refreshTtlSeconds;
    private final String demoAdminToken;

    public AuthService(JdbcTemplate jdbc, StringRedisTemplate redis, JwtService jwt,
                       SmsCodeService smsCodeService,
                       @Value("${app.security.refresh-token-ttl-seconds:604800}") long refreshTtlSeconds,
                       @Value("${app.security.demo-admin-token:}") String demoAdminToken) {
        this.jdbc = jdbc;
        this.redis = redis;
        this.jwt = jwt;
        this.smsCodeService = smsCodeService;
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
        if (!isTenantActive(tenantId)) throw new AuthRejected(403, TENANT_DISABLED_MESSAGE);
        return issuePair(tenantId, username, (String) row.get("role"));
    }

    /** 仅供 H5 / 模拟器自动登录演示租户使用；演示账号无平台权限、无跨租户权限。 */
    public Map<String, Object> demoLogin() {
        return login("demo", "ElderDemo@2026");
    }

    /** 手机号验证码登录：绑定所选租户类型/机构，JWT 含 tid + role，展示信息来自真实登录返回。 */
    public Map<String, Object> phoneLogin(String tenantId, String phone, String code) {
        Map<String, Object> dir = smsCodeService.requirePublicDemoTenant(tenantId);
        if (phone == null || !phone.matches("1[3-9]\\d{9}")) {
            throw BusinessException.badRequest("请输入正确的 11 位手机号码");
        }
        smsCodeService.verifyCode(tenantId, phone, code);
        String username = (String) dir.get("demo_username");
        String expectedRole = (String) dir.get("demo_role");
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT username, role, status, display_name FROM sys_account WHERE tenant_id = ? AND username = ?",
                tenantId, username);
        if (rows.isEmpty()) throw new AuthRejected(401, "机构账号不存在，请联系社区工作人员");
        Map<String, Object> account = rows.get(0);
        if (!"ACTIVE".equals(account.get("status"))) throw new AuthRejected(403, TENANT_DISABLED_MESSAGE);
        String role = (String) account.get("role");
        if (expectedRole != null && !expectedRole.equals(role)) role = expectedRole;

        Map<String, Object> tokens = issuePair(tenantId, (String) account.get("username"), role);
        tokens.put("tenantName", dir.get("display_name"));
        tokens.put("tenantType", dir.get("tenant_type"));
        tokens.put("tenantTypeName", dir.get("type_name"));
        tokens.put("communityLabel", dir.get("community_label"));
        tokens.put("displayName", account.get("display_name"));
        tokens.put("demo", true);
        return tokens;
    }

    /** 公开只读：按手机号查询后台预绑定老人与机构，供安伴终端自动带入，不返回任何凭证。 */
    public Map<String, Object> phoneBinding(String phone) {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("bound", false);
        info.put("publicReadOnly", true);
        if (phone == null || !phone.matches("1[3-9]\\d{9}")) {
            info.put("message", "请输入正确的 11 位手机号码");
            return info;
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT b.tenant_id, b.elder_user_id, b.family_user_id, u.name AS elder_name, "
                        + "d.display_name, d.tenant_type, d.type_name, d.community_label "
                        + "FROM elder_phone_binding b "
                        + "JOIN sys_user u ON u.id = b.elder_user_id AND u.tenant_id = b.tenant_id "
                        + "JOIN sys_tenant_directory d ON d.tenant_id = b.tenant_id "
                        + "WHERE b.phone = ?", phone);
        if (rows.isEmpty()) {
            info.put("message", "这个手机号还没有绑定长辈，请联系社区工作人员登记后再登录");
            return info;
        }
        Map<String, Object> row = rows.get(0);
        info.put("bound", true);
        info.put("phone", phone);
        info.put("tenantId", row.get("tenant_id"));
        info.put("tenantName", row.get("display_name"));
        info.put("tenantType", row.get("tenant_type"));
        info.put("tenantTypeName", row.get("type_name"));
        info.put("communityLabel", row.get("community_label"));
        info.put("elderUserId", row.get("elder_user_id"));
        info.put("elderName", row.get("elder_name"));
        if (row.get("family_user_id") != null) {
            List<String> familyNames = jdbc.queryForList(
                    "SELECT name FROM sys_user WHERE id = ? AND tenant_id = ?", String.class,
                    row.get("family_user_id"), row.get("tenant_id"));
            if (!familyNames.isEmpty()) {
                info.put("familyUserId", row.get("family_user_id"));
                info.put("familyName", familyNames.get(0));
            }
        }
        info.put("message", "已绑定长辈 " + row.get("elder_name") + "，所属 " + row.get("display_name"));
        return info;
    }

    /** 安伴老人终端本人身份登录：手机号后台预绑定自动带入机构；保留显式演示租户路径以兼容既有测试。 */
    public Map<String, Object> elderLogin(String tenantId, String phone, String code) {
        if (phone == null || !phone.matches("1[3-9]\\d{9}")) {
            throw BusinessException.badRequest("请输入正确的 11 位手机号码");
        }
        Map<String, Object> binding = phoneBinding(phone);
        if (Boolean.TRUE.equals(binding.get("bound"))) {
            String boundTenant = (String) binding.get("tenantId");
            if (tenantId != null && !tenantId.isBlank() && !boundTenant.equals(tenantId)) {
                throw new AuthRejected(403, "这个手机号绑定的机构与所选机构不一致，请直接登录");
            }
            tenantId = boundTenant;
        } else if (tenantId == null || tenantId.isBlank()) {
            throw new AuthRejected(403, "这个手机号还没有绑定长辈，请联系社区工作人员登记后再登录");
        }
        Map<String, Object> dir = smsCodeService.requirePublicDemoTenant(tenantId);
        smsCodeService.verifyCode(tenantId, phone, code);
        Map<String, Object> profile = elderProfileFor(tenantId);
        if (!profile.containsKey("elderUserId")) {
            throw new AuthRejected(404, "当前机构暂无演示长辈档案");
        }
        String username = (String) dir.get("demo_username");
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT username, status FROM sys_account WHERE tenant_id = ? AND username = ?", tenantId, username);
        if (rows.isEmpty()) throw new AuthRejected(401, "机构账号不存在，请联系社区工作人员");
        if (!"ACTIVE".equals(rows.get(0).get("status"))) throw new AuthRejected(403, TENANT_DISABLED_MESSAGE);

        Map<String, Object> tokens = issuePair(tenantId, username, "ELDER");
        tokens.putAll(profile);
        if (Boolean.TRUE.equals(binding.get("bound"))) {
            tokens.put("elderUserId", binding.get("elderUserId"));
            tokens.put("elderName", binding.get("elderName"));
            if (binding.get("familyUserId") != null) {
                tokens.put("familyUserId", binding.get("familyUserId"));
                tokens.put("familyName", binding.get("familyName"));
            }
        }
        tokens.put("tenantName", dir.get("display_name"));
        tokens.put("tenantType", dir.get("tenant_type"));
        tokens.put("tenantTypeName", dir.get("type_name"));
        tokens.put("communityLabel", dir.get("community_label"));
        tokens.put("identity", "ELDER_SELF");
        tokens.put("demo", true);
        return tokens;
    }

    /**
     * 当前租户绑定的老人本人档案：仅从 sys_user 真实记录与订单/预约关联读取，不编造亲属关系。
     * 非演示租户返回空 Map，避免泄露任何真实租户信息。
     */
    public Map<String, Object> elderProfileFor(String tenantId) {
        Map<String, Object> info = new LinkedHashMap<>();
        if (tenantId == null || !isDemoTenant(tenantId)) return info;
        List<Map<String, Object>> elders = jdbc.queryForList(
                "SELECT id, name FROM sys_user WHERE tenant_id = ? AND role = 'ELDER' ORDER BY id ASC LIMIT 1", tenantId);
        if (elders.isEmpty()) return info;
        Map<String, Object> elder = elders.get(0);
        long elderId = ((Number) elder.get("id")).longValue();
        info.put("elderUserId", elderId);
        info.put("elderName", elder.get("name"));
        List<Map<String, Object>> families = jdbc.queryForList("""
                SELECT u.id, u.name FROM sys_user u
                WHERE u.tenant_id = ? AND u.role = 'FAMILY'
                  AND u.id IN (
                    SELECT family_user_id FROM service_order WHERE tenant_id = ? AND elder_user_id = ?
                    UNION
                    SELECT family_user_id FROM appointment WHERE tenant_id = ? AND elder_user_id = ?
                  )
                ORDER BY u.id ASC LIMIT 1
                """, tenantId, tenantId, elderId, tenantId, elderId);
        if (!families.isEmpty()) {
            info.put("familyUserId", ((Number) families.get(0).get("id")).longValue());
            info.put("familyName", families.get(0).get("name"));
        }
        return info;
    }

    /** 当前认证租户的公开展示信息，供首页显著展示「所属机构 + 类型 + 角色 + 租户标识」。 */
    public Map<String, Object> tenantDisplay(String tenantId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT d.tenant_id, d.tenant_type, d.type_name, d.display_name, d.community_label, t.is_demo
                FROM sys_tenant_directory d
                JOIN sys_tenant t ON t.tenant_id = d.tenant_id
                WHERE d.tenant_id = ? AND d.public_listed = 1
                """, tenantId);
        Map<String, Object> info = new LinkedHashMap<>();
        if (rows.isEmpty()) {
            info.put("tenantId", tenantId);
            info.put("tenantName", "智慧养老演示租户");
            info.put("tenantType", "COMMUNITY_STATION");
            info.put("tenantTypeName", "社区养老站");
            info.put("communityLabel", "演示社区");
            info.put("isDemo", true);
            return info;
        }
        Map<String, Object> row = rows.get(0);
        info.put("tenantId", row.get("tenant_id"));
        info.put("tenantName", row.get("display_name"));
        info.put("tenantType", row.get("tenant_type"));
        info.put("tenantTypeName", row.get("type_name"));
        info.put("communityLabel", row.get("community_label"));
        info.put("isDemo", ((Number) row.get("is_demo")).intValue() == 1);
        return info;
    }

    public Map<String, Object> refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) throw new AuthRejected(401, "缺少 refresh token");
        String key = REFRESH_PREFIX + JwtService.sha256(refreshToken);
        String value = redis.opsForValue().get(key);
        if (value == null) throw new AuthRejected(401, "refresh token 无效或已过期");
        String[] parts = value.split("\\|", -1);
        if (parts.length != 3) throw new AuthRejected(401, "refresh token 格式错误");
        String tenantId = parts[0], username = parts[1], role = parts[2];
        if (!isTenantActive(tenantId)) throw new AuthRejected(403, TENANT_DISABLED_MESSAGE);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT role, status FROM sys_account WHERE username = ? AND tenant_id = ?", username, tenantId);
        if (rows.isEmpty() || !"ACTIVE".equals(rows.get(0).get("status"))) {
            throw new AuthRejected(401, "账号已停用");
        }
        // 轮换：旧 refresh token 立即作废；老人终端 ELDER 身份在刷新后保持不变
        redis.delete(key);
        if (!"ELDER".equals(role)) role = (String) rows.get(0).get("role");
        return issuePair(tenantId, username, role);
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
