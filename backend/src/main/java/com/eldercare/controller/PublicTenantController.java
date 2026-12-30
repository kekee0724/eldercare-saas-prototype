package com.eldercare.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.common.BusinessException;
import com.eldercare.security.AuthService;
import com.eldercare.security.JwtService;
import com.eldercare.service.TenantDistanceService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 公开只读租户类型与演示机构目录：字段白名单，仅返回演示/公开字段，不泄漏真实租户隐私。
 * 绑定机构列表属于身份验证后的第 2 步，必须携带 X-Phone-Verify-Token，未验手机号一律 401。
 */
@RestController
@RequestMapping("/api/public")
public class PublicTenantController {
    private static final Set<String> TYPES = Set.of("COMMUNITY_STATION", "CARE_FACILITY", "HOME_SERVICE");

    private final JdbcTemplate jdbc;
    private final AuthService authService;
    private final JwtService jwt;

    public PublicTenantController(JdbcTemplate jdbc, AuthService authService, JwtService jwt) {
        this.jdbc = jdbc;
        this.authService = authService;
        this.jwt = jwt;
    }

    /**
     * 第 2 步：凭手机号验证凭证或已认证 JWT 查询绑定机构。
     * 未带任何凭证（未验证手机号）一律 401 拒绝，禁止先选机构再验手机号。
     */
    @GetMapping("/phone-binding")
    public ApiResponse<Map<String, Object>> phoneBinding(
            @RequestParam(required = false) String phone,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng,
            @RequestHeader(value = "X-Phone-Verify-Token", required = false) String verifyToken,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        if (verifyToken != null && !verifyToken.isBlank()) {
            return ApiResponse.ok(authService.verifiedPhoneBinding(verifyToken, phone, lat, lng));
        }
        if (authorization != null && authorization.startsWith("Bearer ")) {
            var claims = jwt.verify(authorization.substring(7).trim());
            if (claims == null) throw new AuthService.AuthRejected(401, "登录已过期，请先输入手机号并完成验证码验证");
            String tenantId = claims.path("tid").asText();
            String username = claims.path("sub").asText();
            if (!authService.isTenantActive(tenantId)
                    || !authService.accountStatus(username, tenantId).contains("ACTIVE")) {
                throw new AuthService.AuthRejected(401, "登录已过期，请先输入手机号并完成验证码验证");
            }
            Map<String, Object> result = authService.phoneBinding(phone, lat, lng);
            result.remove("publicReadOnly");
            result.put("verifiedPhone", true);
            result.put("authenticated", true);
            result.put("loginOrder", "PHONE_CODE_THEN_ORGANISATION");
            return ApiResponse.ok(result);
        }
        throw new AuthService.AuthRejected(401, "请先输入手机号并完成验证码验证，再选择机构");
    }

    @GetMapping("/tenant-types")
    public ApiResponse<Map<String, Object>> tenantTypes() {
        List<Map<String, Object>> items = List.of(
                type("COMMUNITY_STATION", "社区养老站", "面向社区的日间照料与助老服务站"),
                type("CARE_FACILITY", "养老机构", "面向机构入住老人的照护与康复服务"),
                type("HOME_SERVICE", "居家服务商", "面向居家上门的护理与巡检服务")
        );
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("publicReadOnly", true);
        data.put("items", items);
        return ApiResponse.ok(data);
    }

    @GetMapping("/tenants")
    public ApiResponse<Map<String, Object>> tenants(@RequestParam(required = false) String type,
                                                    @RequestParam(required = false) Double lat,
                                                    @RequestParam(required = false) Double lng,
                                                    @RequestParam(required = false, defaultValue = "false") boolean sortByDistance) {
        if (type != null && !type.isBlank() && !TYPES.contains(type)) {
            throw BusinessException.badRequest("无效的租户类型");
        }
        String sql = """
                SELECT d.tenant_id, d.tenant_type, d.type_name, d.display_name, d.community_label,
                       d.latitude, d.longitude,
                       d.demo_phone, d.demo_code, d.demo_role, d.demo_username,
                       t.status, t.is_demo, d.public_listed
                FROM sys_tenant_directory d
                JOIN sys_tenant t ON t.tenant_id = d.tenant_id
                WHERE d.public_listed = 1
                """;
        List<Map<String, Object>> rows = (type == null || type.isBlank())
                ? jdbc.queryForList(sql + " ORDER BY d.sort_order, d.tenant_id")
                : jdbc.queryForList(sql + " AND d.tenant_type = ? ORDER BY d.sort_order, d.tenant_id", type);
        TenantDistanceService.Location loc = TenantDistanceService.resolve(lat, lng);

        List<Map<String, Object>> publicItems = new java.util.ArrayList<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("tenantId", row.get("tenant_id"));
            item.put("tenantType", row.get("tenant_type"));
            item.put("tenantTypeName", row.get("type_name"));
            item.put("displayName", row.get("display_name"));
            item.put("communityLabel", row.get("community_label"));
            item.put("latitude", row.get("latitude"));
            item.put("longitude", row.get("longitude"));
            TenantDistanceService.attachDistance(item, loc);
            item.put("status", row.get("status"));
            item.put("isDemo", ((Number) row.get("is_demo")).intValue() == 1);
            item.put("demoPhone", row.get("demo_phone"));
            item.put("demoCode", row.get("demo_code"));
            item.put("demoRole", row.get("demo_role"));
            item.put("demoUsername", row.get("demo_username"));
            item.put("publicListed", ((Number) row.get("public_listed")).intValue() == 1);
            publicItems.add(item);
        }
        if (sortByDistance || (lat != null && lng != null)) {
            publicItems.sort((a, b) -> {
                Double da = (Double) a.get("distanceKm");
                Double db = (Double) b.get("distanceKm");
                if (da == null && db == null) return 0;
                if (da == null) return 1;
                if (db == null) return -1;
                return Double.compare(da, db);
            });
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("publicReadOnly", true);
        data.put("publicFieldsOnly", true);
        data.putAll(TenantDistanceService.locationInfo(loc));
        data.put("privacyNote", "仅返回演示/公开字段；不返回真实租户联系人、账号哈希、令牌或内部地址");
        data.put("items", publicItems);
        return ApiResponse.ok(data);
    }

    private static Map<String, Object> type(String code, String name, String description) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("code", code);
        item.put("name", name);
        item.put("description", description);
        return item;
    }
}
