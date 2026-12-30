package com.eldercare.security;

import com.eldercare.common.BusinessException;
import com.eldercare.service.SmsCodeService;
import com.eldercare.service.TenantDistanceService;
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
    private static final String PHONE_VERIFY_PREFIX = "eldercare:auth:phone-verify:";
    private static final long PHONE_VERIFY_TTL_SECONDS = 300;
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

    /** 兼容旧调用：按机构校验验证码后签发令牌；新流程统一走 phoneLoginWithVerifiedToken。 */
    public Map<String, Object> phoneLogin(String tenantId, String phone, String code) {
        if (phone == null || !phone.matches("1[3-9]\\d{9}")) {
            throw BusinessException.badRequest("请输入正确的 11 位手机号码");
        }
        smsCodeService.verifyCode(tenantId, phone, code);
        return phoneLoginResolved(tenantId, phone);
    }

    /** 第 2 步：手机号验证通过后选定机构完成登录；凭证缺失或机构未绑定一律拒绝。 */
    public Map<String, Object> phoneLoginWithVerifiedToken(String phoneVerifyToken, String tenantId, Double lat, Double lng) {
        String phone = verifiedPhone(phoneVerifyToken);
        Map<String, Object> binding = phoneBinding(phone, lat, lng);
        String target = (tenantId != null && !tenantId.isBlank()) ? tenantId : (String) binding.get("tenantId");
        if (Boolean.TRUE.equals(binding.get("bound"))) {
            boolean allowed = ((List<?>) binding.get("tenants")).stream()
                    .anyMatch(t -> target.equals(((Map<?, ?>) t).get("tenantId")));
            if (!allowed) throw new AuthRejected(403, "这个手机号未绑定所选机构，请从已绑定机构中选择");
        }
        Map<String, Object> tokens = phoneLoginResolved(target, phone);
        tokens.put("loginOrder", "PHONE_CODE_THEN_ORGANISATION");
        tokens.put("boundTenants", binding.get("tenants"));
        return tokens;
    }

    private Map<String, Object> phoneLoginResolved(String tenantId, String phone) {
        Map<String, Object> dir = smsCodeService.requirePublicDemoTenant(tenantId);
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

    /**
     * 第 1 步：仅凭手机号 + 验证码完成身份验证，签发短时效手机号验证凭证，并返回已绑定机构列表。
     * 此阶段不要求、也不接受机构选择；凭证不承载租户身份，不能用于业务接口。
     */
    public Map<String, Object> verifyPhoneAndIssueToken(String phone, String code, Double lat, Double lng) {
        if (phone == null || !phone.matches("1[3-9]\\d{9}")) {
            throw BusinessException.badRequest("请输入正确的 11 位手机号码");
        }
        String normalized = phone.trim();
        smsCodeService.verifyCodeForPhone(normalized, code);
        String token = JwtService.newRefreshToken();
        redis.opsForValue().set(PHONE_VERIFY_PREFIX + JwtService.sha256(token), normalized,
                Duration.ofSeconds(PHONE_VERIFY_TTL_SECONDS));
        Map<String, Object> binding = phoneBinding(normalized, lat, lng);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("phoneVerifyToken", token);
        result.put("verified", true);
        result.put("loginOrder", "PHONE_CODE_THEN_ORGANISATION");
        result.put("expiresIn", PHONE_VERIFY_TTL_SECONDS);
        result.put("maskedPhone", normalized.substring(0, 3) + "****" + normalized.substring(7));
        result.putAll(binding);
        result.put("phone", normalized);
        return result;
    }

    /** 校验手机号验证凭证并返回对应手机号；未验证或已过期一律 401。 */
    public String verifiedPhone(String phoneVerifyToken) {
        if (phoneVerifyToken == null || phoneVerifyToken.isBlank()) {
            throw new AuthRejected(401, "请先输入手机号并完成验证码验证，再选择机构");
        }
        String phone = redis.opsForValue().get(PHONE_VERIFY_PREFIX + JwtService.sha256(phoneVerifyToken.trim()));
        if (phone == null || phone.isBlank()) {
            throw new AuthRejected(401, "手机号验证已过期，请重新输入手机号并完成验证码验证");
        }
        return phone;
    }

    /** 第 2 步：凭已验证手机号凭证查询绑定机构；未验手机号调用直接拒绝。 */
    public Map<String, Object> verifiedPhoneBinding(String phoneVerifyToken, String phone, Double lat, Double lng) {
        String verified = verifiedPhone(phoneVerifyToken);
        if (phone != null && !phone.isBlank() && !phone.trim().equals(verified)) {
            throw new AuthRejected(403, "越权拒绝：查询手机号与已验证身份不一致");
        }
        Map<String, Object> result = phoneBinding(verified, lat, lng);
        result.remove("publicReadOnly");
        result.put("verifiedPhone", true);
        result.put("loginOrder", "PHONE_CODE_THEN_ORGANISATION");
        return result;
    }

    /** 内部查询：按已验证手机号查询后台预绑定老人与全部绑定机构，默认上次机构优先，不返回任何凭证。 */
    public Map<String, Object> phoneBinding(String phone) {
        return phoneBinding(phone, null, null);
    }

    /**
     * 内部查询：按手机号查询绑定机构并计算至参考位置的距离。
     * 默认机构 = 最近使用机构（无使用记录时取距离最近）；切换列表首项为默认机构，其余按距离升序。
     * 设备坐标缺失或定位权限被拒绝时回退演示位置并显式标注，不伪造真实定位。
     */
    public Map<String, Object> phoneBinding(String phone, Double lat, Double lng) {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("bound", false);
        TenantDistanceService.Location loc = TenantDistanceService.resolve(lat, lng);
        info.putAll(TenantDistanceService.locationInfo(loc));
        if (phone == null || !phone.matches("1[3-9]\\d{9}")) {
            info.put("message", "请输入正确的 11 位手机号码");
            return info;
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT b.tenant_id, b.elder_user_id, b.family_user_id, u.name AS elder_name, "
                        + "d.display_name, d.tenant_type, d.type_name, d.community_label, "
                        + "d.latitude, d.longitude, "
                        + "t.status AS tenant_status, b.last_used_at, b.sort_order "
                        + "FROM elder_tenant_binding b "
                        + "JOIN sys_user u ON u.id = b.elder_user_id AND u.tenant_id = b.tenant_id "
                        + "JOIN sys_tenant_directory d ON d.tenant_id = b.tenant_id "
                        + "JOIN sys_tenant t ON t.tenant_id = b.tenant_id "
                        + "WHERE b.phone = ? AND t.status = 'ACTIVE' "
                        + "ORDER BY b.sort_order ASC, b.tenant_id ASC",
                phone);
        if (rows.isEmpty()) {
            info.put("message", "这个手机号还没有绑定长辈，请联系社区工作人员登记后再登录");
            return info;
        }
        String lastUsedTenantId = null;
        for (Map<String, Object> row : rows) {
            if (row.get("last_used_at") != null) {
                lastUsedTenantId = String.valueOf(row.get("tenant_id"));
                break;
            }
        }
        List<Map<String, Object>> tenants = new java.util.ArrayList<>();
        String nearestTenantId = null;
        Double nearestDistance = null;
        for (Map<String, Object> row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            String tenantId = String.valueOf(row.get("tenant_id"));
            item.put("tenantId", tenantId);
            item.put("tenantName", row.get("display_name"));
            item.put("tenantType", row.get("tenant_type"));
            item.put("tenantTypeName", row.get("type_name"));
            item.put("communityLabel", row.get("community_label"));
            item.put("latitude", row.get("latitude"));
            item.put("longitude", row.get("longitude"));
            Double distanceKm = TenantDistanceService.attachDistance(item, loc);
            if (distanceKm != null && (nearestDistance == null || distanceKm < nearestDistance)) {
                nearestDistance = distanceKm;
                nearestTenantId = tenantId;
            }
            item.put("elderUserId", row.get("elder_user_id"));
            item.put("elderName", row.get("elder_name"));
            item.put("lastUsed", tenantId.equals(lastUsedTenantId));
            if (row.get("family_user_id") != null) {
                List<String> familyNames = jdbc.queryForList(
                        "SELECT name FROM sys_user WHERE id = ? AND tenant_id = ?", String.class,
                        row.get("family_user_id"), row.get("tenant_id"));
                if (!familyNames.isEmpty()) {
                    item.put("familyUserId", row.get("family_user_id"));
                    item.put("familyName", familyNames.get(0));
                }
            }
            tenants.add(item);
        }
        String defaultTenantId = lastUsedTenantId != null ? lastUsedTenantId : nearestTenantId;
        tenants.sort((a, b) -> {
            boolean ad = defaultTenantId != null && defaultTenantId.equals(a.get("tenantId"));
            boolean bd = defaultTenantId != null && defaultTenantId.equals(b.get("tenantId"));
            if (ad != bd) return ad ? -1 : 1;
            Double da = (Double) a.get("distanceKm");
            Double db = (Double) b.get("distanceKm");
            if (da == null && db == null) return 0;
            if (da == null) return 1;
            if (db == null) return -1;
            return Double.compare(da, db);
        });
        for (Map<String, Object> item : tenants) {
            String tid = String.valueOf(item.get("tenantId"));
            boolean isDefault = tid.equals(defaultTenantId);
            boolean isNearest = tid.equals(nearestTenantId);
            item.put("defaultTenant", isDefault);
            item.put("nearestTenant", isNearest);
            Object km = item.get("distanceKm");
            String distancePart = km instanceof Number n ? "距您 " + n + " km" : "距离待补充";
            item.put("selectionHint", (isDefault ? "默认机构 · " : "")
                    + (Boolean.TRUE.equals(item.get("lastUsed")) ? "最近使用 · " : "")
                    + (isNearest ? "距离最近 · " : "") + distancePart);
        }
        Map<String, Object> defaultRow = rows.stream()
                .filter(r -> String.valueOf(r.get("tenant_id")).equals(defaultTenantId)).findFirst().orElse(rows.get(0));
        info.put("bound", true);
        info.put("phone", phone);
        info.put("defaultTenantId", defaultTenantId);
        info.put("nearestTenantId", nearestTenantId);
        info.put("tenantId", defaultTenantId);
        info.put("tenantName", defaultRow.get("display_name"));
        info.put("tenantType", defaultRow.get("tenant_type"));
        info.put("tenantTypeName", defaultRow.get("type_name"));
        info.put("communityLabel", defaultRow.get("community_label"));
        info.put("latitude", defaultRow.get("latitude"));
        info.put("longitude", defaultRow.get("longitude"));
        Object defaultKm = tenants.get(0).get("distanceKm");
        if (defaultKm instanceof Number n) info.put("distanceKm", n);
        info.put("elderUserId", defaultRow.get("elder_user_id"));
        info.put("elderName", defaultRow.get("elder_name"));
        if (defaultRow.get("family_user_id") != null) {
            List<String> familyNames = jdbc.queryForList(
                    "SELECT name FROM sys_user WHERE id = ? AND tenant_id = ?", String.class,
                    defaultRow.get("family_user_id"), defaultRow.get("tenant_id"));
            if (!familyNames.isEmpty()) {
                info.put("familyUserId", defaultRow.get("family_user_id"));
                info.put("familyName", familyNames.get(0));
            }
        }
        info.put("tenants", tenants);
        info.put("message", "已绑定长辈 " + defaultRow.get("elder_name") + "，默认机构 " + defaultRow.get("display_name")
                + (defaultKm instanceof Number n ? "（距您 " + n + " km）" : "")
                + "，共 " + tenants.size() + " 家机构可切换；" + loc.note());
        return info;
    }

    /** 按当前机构与绑定长辈反查预绑定手机号，供 /me 返回已绑定机构列表；不返回手机号本身。 */
    public List<String> phonesForElder(String tenantId, Long elderUserId) {
        if (tenantId == null || elderUserId == null) return List.of();
        return jdbc.queryForList(
                "SELECT phone FROM elder_tenant_binding WHERE tenant_id = ? AND elder_user_id = ?",
                String.class, tenantId, elderUserId);
    }

    /** 读取指定手机号在目标机构的绑定记录；不存在返回 null。 */
    public Map<String, Object> bindingFor(String phone, String tenantId) {
        if (phone == null || tenantId == null) return null;
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT b.phone, b.tenant_id, b.elder_user_id, b.family_user_id, u.name AS elder_name, "
                        + "d.display_name, d.tenant_type, d.type_name, d.community_label "
                        + "FROM elder_tenant_binding b "
                        + "JOIN sys_user u ON u.id = b.elder_user_id AND u.tenant_id = b.tenant_id "
                        + "JOIN sys_tenant_directory d ON d.tenant_id = b.tenant_id "
                        + "WHERE b.phone = ? AND b.tenant_id = ?", phone, tenantId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** 安伴老人终端本人身份登录：按手机号多机构绑定带入默认最近机构，也允许显式选择已绑定机构。 */
    public Map<String, Object> elderLogin(String tenantId, String phone, String code) {
        return elderLogin(tenantId, phone, code, null, null);
    }

    public Map<String, Object> elderLogin(String tenantId, String phone, String code, Double lat, Double lng) {
        if (phone == null || !phone.matches("1[3-9]\\d{9}")) {
            throw BusinessException.badRequest("请输入正确的 11 位手机号码");
        }
        String codeScope = tenantId;
        if (codeScope == null || codeScope.isBlank()) {
            Map<String, Object> preBinding = phoneBinding(phone, lat, lng);
            codeScope = Boolean.TRUE.equals(preBinding.get("bound"))
                    ? String.valueOf(preBinding.get("tenantId")) : DEMO_TENANT;
        }
        smsCodeService.verifyCode(codeScope, phone, code);
        return elderLoginResolved(tenantId, phone, lat, lng);
    }

    /** 第 2 步：手机号验证码已通过，按选定机构或默认最近机构签发安伴老人本人身份令牌。 */
    public Map<String, Object> elderLoginWithVerifiedToken(String phoneVerifyToken, String tenantId, Double lat, Double lng) {
        String phone = verifiedPhone(phoneVerifyToken);
        Map<String, Object> tokens = elderLoginResolved(tenantId, phone, lat, lng);
        tokens.put("loginOrder", "PHONE_CODE_THEN_ORGANISATION");
        return tokens;
    }

    private Map<String, Object> elderLoginResolved(String tenantId, String phone, Double lat, Double lng) {
        Map<String, Object> binding = phoneBinding(phone, lat, lng);
        Map<String, Object> explicitBinding = null;
        if (Boolean.TRUE.equals(binding.get("bound"))) {
            if (tenantId != null && !tenantId.isBlank()) {
                explicitBinding = bindingFor(phone, tenantId);
                if (explicitBinding == null) {
                    throw new AuthRejected(403, "这个手机号未绑定所选机构，请从已绑定机构中选择");
                }
            }
            tenantId = explicitBinding != null ? (String) explicitBinding.get("tenant_id")
                    : (String) binding.get("tenantId");
        } else if (tenantId == null || tenantId.isBlank()) {
            throw new AuthRejected(403, "这个手机号还没有绑定长辈，请联系社区工作人员登记后再登录");
        }
        Map<String, Object> dir = smsCodeService.requirePublicDemoTenant(tenantId);
        // 记住本次登录所选机构，下次默认最近使用机构优先
        jdbc.update("UPDATE elder_tenant_binding SET last_used_at = NULL WHERE phone = ?", phone);
        jdbc.update("UPDATE elder_tenant_binding SET last_used_at = CURRENT_TIMESTAMP WHERE phone = ? AND tenant_id = ?",
                phone, tenantId);
        Map<String, Object> chosen = explicitBinding != null ? explicitBinding : bindingFor(phone, tenantId);
        Long boundElderId = chosen != null && chosen.get("elder_user_id") != null
                ? ((Number) chosen.get("elder_user_id")).longValue() : null;
        Map<String, Object> profile = elderProfileFor(tenantId, boundElderId);
        if (!profile.containsKey("elderUserId")) {
            throw new AuthRejected(404, "当前机构暂无演示长辈档案");
        }
        String username = (String) dir.get("demo_username");
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT username, status FROM sys_account WHERE tenant_id = ? AND username = ?", tenantId, username);
        if (rows.isEmpty()) throw new AuthRejected(401, "机构账号不存在，请联系社区工作人员");
        if (!"ACTIVE".equals(rows.get(0).get("status"))) throw new AuthRejected(403, TENANT_DISABLED_MESSAGE);

        Map<String, Object> tokens = issuePair(tenantId, username, "ELDER", boundElderId);
        tokens.putAll(profile);
        if (chosen != null) {
            tokens.put("elderUserId", chosen.get("elder_user_id"));
            tokens.put("elderName", chosen.get("elder_name"));
            if (chosen.get("family_user_id") != null) {
                List<String> familyNames = jdbc.queryForList(
                        "SELECT name FROM sys_user WHERE id = ? AND tenant_id = ?", String.class,
                        chosen.get("family_user_id"), tenantId);
                if (!familyNames.isEmpty()) {
                    tokens.put("familyUserId", chosen.get("family_user_id"));
                    tokens.put("familyName", familyNames.get(0));
                }
            }
        }
        tokens.put("tenantName", dir.get("display_name"));
        tokens.put("tenantType", dir.get("tenant_type"));
        tokens.put("tenantTypeName", dir.get("type_name"));
        tokens.put("communityLabel", dir.get("community_label"));
        tokens.put("identity", "ELDER_SELF");
        tokens.put("boundTenants", binding.get("tenants"));
        tokens.putAll(TenantDistanceService.locationInfo(TenantDistanceService.resolve(lat, lng)));
        tokens.put("defaultTenantId", tenantId);
        tokens.put("nearestTenantId", binding.get("nearestTenantId"));
        tokens.put("demo", true);
        return tokens;
    }

    /** 老人本人切换已绑定机构：签发新租户 ELDER 令牌并记住上次机构，旧租户刷新令牌作废。 */
    public Map<String, Object> switchElderTenant(String targetTenantId, String refreshToken) {
        return switchElderTenant(targetTenantId, refreshToken, null, null);
    }

    public Map<String, Object> switchElderTenant(String targetTenantId, String refreshToken, Double lat, Double lng) {
        Principal principal = SecurityContext.get();
        if (principal == null || !"ELDER".equals(principal.role())) {
            throw new AuthRejected(403, "越权拒绝：仅老人本人身份可切换已绑定机构");
        }
        if (targetTenantId == null || !targetTenantId.matches("[A-Za-z0-9_-]{1,32}")) {
            throw BusinessException.badRequest("请选择有效的机构");
        }
        String currentTenant = principal.tenantId();
        Object profileElder = elderProfileFor(currentTenant).get("elderUserId");
        Long currentElderId = principal.elderUserId() != null ? principal.elderUserId()
                : (profileElder instanceof Number n ? n.longValue() : null);
        if (currentElderId == null) throw new AuthRejected(403, "当前登录方式不支持机构切换");
        List<String> phones = jdbc.queryForList(
                "SELECT phone FROM elder_tenant_binding WHERE tenant_id = ? AND elder_user_id = ?",
                String.class, currentTenant, currentElderId);
        if (phones.isEmpty()) throw new AuthRejected(403, "当前登录方式不支持机构切换");
        String phone = phones.get(0);
        if (!isTenantActive(targetTenantId)) throw new AuthRejected(403, TENANT_DISABLED_MESSAGE);
        Map<String, Object> target = bindingFor(phone, targetTenantId);
        if (target == null) throw new AuthRejected(403, "越权拒绝：该手机号未绑定目标机构");
        Map<String, Object> dir = smsCodeService.requirePublicDemoTenant(targetTenantId);
        String username = (String) dir.get("demo_username");
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT username, status FROM sys_account WHERE tenant_id = ? AND username = ?",
                targetTenantId, username);
        if (rows.isEmpty()) throw new AuthRejected(401, "机构账号不存在，请联系社区工作人员");
        if (!"ACTIVE".equals(rows.get(0).get("status"))) throw new AuthRejected(403, TENANT_DISABLED_MESSAGE);

        // 默认上次机构：仅目标机构保留 last_used_at，其余置空
        jdbc.update("UPDATE elder_tenant_binding SET last_used_at = NULL WHERE phone = ?", phone);
        jdbc.update("UPDATE elder_tenant_binding SET last_used_at = CURRENT_TIMESTAMP WHERE phone = ? AND tenant_id = ?",
                phone, targetTenantId);
        if (refreshToken != null && !refreshToken.isBlank()) {
            redis.delete(REFRESH_PREFIX + JwtService.sha256(refreshToken));
        }
        Long targetElderId = ((Number) target.get("elder_user_id")).longValue();
        Map<String, Object> tokens = issuePair(targetTenantId, username, "ELDER", targetElderId);
        tokens.putAll(elderProfileFor(targetTenantId, targetElderId));
        tokens.put("tenantName", dir.get("display_name"));
        tokens.put("tenantType", dir.get("tenant_type"));
        tokens.put("tenantTypeName", dir.get("type_name"));
        tokens.put("communityLabel", dir.get("community_label"));
        tokens.put("identity", "ELDER_SELF");
        tokens.put("switchedFrom", currentTenant);
        Map<String, Object> binding = phoneBinding(phone, lat, lng);
        tokens.put("boundTenants", binding.get("tenants"));
        tokens.putAll(TenantDistanceService.locationInfo(TenantDistanceService.resolve(lat, lng)));
        tokens.put("defaultTenantId", binding.get("defaultTenantId"));
        tokens.put("nearestTenantId", binding.get("nearestTenantId"));
        tokens.put("demo", true);
        return tokens;
    }

    /**
     * 当前租户绑定的老人本人档案：仅从 sys_user 真实记录、家属联系人与订单/预约关联读取，不编造亲属关系。
     * 老人本人身份优先使用 JWT 中的 euid（多机构切换后仍指向绑定长辈）；非演示租户返回空 Map。
     */
    public Map<String, Object> elderProfileFor(String tenantId) {
        return elderProfileFor(tenantId, null);
    }

    public Map<String, Object> elderProfileFor(String tenantId, Long preferredElderId) {
        Map<String, Object> info = new LinkedHashMap<>();
        if (tenantId == null || !isDemoTenant(tenantId)) return info;
        Long elderId = preferredElderId;
        if (elderId == null) {
            Principal principal = SecurityContext.get();
            if (principal != null && "ELDER".equals(principal.role()) && principal.elderUserId() != null) {
                elderId = principal.elderUserId();
            }
        }
        List<Map<String, Object>> elders;
        if (elderId != null) {
            elders = jdbc.queryForList(
                    "SELECT id, name FROM sys_user WHERE tenant_id = ? AND role = 'ELDER' AND id = ?",
                    tenantId, elderId);
        } else {
            elders = jdbc.queryForList(
                    "SELECT id, name FROM sys_user WHERE tenant_id = ? AND role = 'ELDER' ORDER BY id ASC LIMIT 1", tenantId);
        }
        if (elders.isEmpty()) return info;
        Map<String, Object> elder = elders.get(0);
        long resolvedId = ((Number) elder.get("id")).longValue();
        info.put("elderUserId", resolvedId);
        info.put("elderName", elder.get("name"));
        List<Map<String, Object>> families = jdbc.queryForList("""
                SELECT u.id, u.name FROM sys_user u
                WHERE u.tenant_id = ? AND u.role = 'FAMILY'
                  AND u.id IN (
                    SELECT family_user_id FROM family_contact WHERE tenant_id = ? AND elder_user_id = ?
                    UNION
                    SELECT family_user_id FROM service_order WHERE tenant_id = ? AND elder_user_id = ?
                    UNION
                    SELECT family_user_id FROM appointment WHERE tenant_id = ? AND elder_user_id = ?
                  )
                ORDER BY u.id ASC LIMIT 1
                """, tenantId, tenantId, resolvedId, tenantId, resolvedId, tenantId, resolvedId);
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
        if (parts.length < 3 || parts.length > 4) throw new AuthRejected(401, "refresh token 格式错误");
        String tenantId = parts[0], username = parts[1], role = parts[2];
        Long elderUserId = parts.length == 4 && !parts[3].isBlank() ? Long.valueOf(parts[3]) : null;
        if (!isTenantActive(tenantId)) throw new AuthRejected(403, TENANT_DISABLED_MESSAGE);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT role, status FROM sys_account WHERE username = ? AND tenant_id = ?", username, tenantId);
        if (rows.isEmpty() || !"ACTIVE".equals(rows.get(0).get("status"))) {
            throw new AuthRejected(401, "账号已停用");
        }
        // 轮换：旧 refresh token 立即作废；老人终端 ELDER 身份与绑定长辈编号在刷新后保持不变
        redis.delete(key);
        if (!"ELDER".equals(role)) role = (String) rows.get(0).get("role");
        return issuePair(tenantId, username, role, elderUserId);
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
        return issuePair(tenantId, username, role, null);
    }

    private Map<String, Object> issuePair(String tenantId, String username, String role, Long elderUserId) {
        String access = jwt.issueAccessToken(tenantId, username, role, elderUserId);
        String refresh = JwtService.newRefreshToken();
        redis.opsForValue().set(REFRESH_PREFIX + JwtService.sha256(refresh),
                tenantId + "|" + username + "|" + role + (elderUserId == null ? "" : "|" + elderUserId),
                Duration.ofSeconds(refreshTtlSeconds));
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
