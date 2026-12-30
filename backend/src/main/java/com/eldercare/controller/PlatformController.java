package com.eldercare.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.common.BusinessException;
import com.eldercare.security.AuditService;
import com.eldercare.security.AuthFilter;
import com.eldercare.security.AuthService;
import com.eldercare.security.PasswordHasher;
import com.eldercare.security.Principal;
import com.eldercare.security.SecurityContext;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** 平台级租户开通/停用与审计查询（仅 PLATFORM_ADMIN 或有效管理令牌可访问）。 */
@RestController
@RequestMapping("/api/platform")
public class PlatformController {
    private final JdbcTemplate jdbc;
    private final AuthService authService;
    private final AuditService auditService;

    public PlatformController(JdbcTemplate jdbc, AuthService authService, AuditService auditService) {
        this.jdbc = jdbc;
        this.authService = authService;
        this.auditService = auditService;
    }

    public record TenantCreateRequest(String tenantId, String name, String contactName,
                                      String adminUsername, String adminPassword) {}
    public record TenantStatusRequest(String status) {}

    @GetMapping("/tenants")
    public ApiResponse<List<Map<String, Object>>> tenants() {
        return ApiResponse.ok(jdbc.queryForList(
                "SELECT tenant_id, name, status, is_demo, contact_name, created_at, updated_at FROM sys_tenant ORDER BY tenant_id"));
    }

    @PostMapping("/tenants")
    public ApiResponse<Map<String, Object>> createTenant(@RequestBody TenantCreateRequest req,
                                                         HttpServletRequest request) {
        String tenantId = req.tenantId();
        if (tenantId == null || !tenantId.matches("[A-Za-z0-9_-]{1,32}")) {
            throw BusinessException.badRequest("tenantId 必须为 1-32 位字母/数字/下划线/连字符");
        }
        if (req.name() == null || req.name().isBlank()) throw BusinessException.badRequest("租户名称不能为空");
        if (req.adminUsername() == null || !req.adminUsername().matches("[A-Za-z0-9_.-]{3,64}")) {
            throw BusinessException.badRequest("管理员用户名格式不合法");
        }
        if (req.adminPassword() == null || req.adminPassword().length() < 12) {
            throw BusinessException.badRequest("管理员密码至少 12 位");
        }
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM sys_tenant WHERE tenant_id = ?", Integer.class, tenantId);
        if (exists != null && exists > 0) throw BusinessException.conflict("租户已存在");
        jdbc.update("INSERT INTO sys_tenant (tenant_id, name, status, is_demo, contact_name) VALUES (?, ?, 'ACTIVE', 0, ?)",
                tenantId, req.name(), req.contactName());
        jdbc.update("INSERT INTO sys_account (tenant_id, username, password_hash, role, status, display_name) "
                        + "VALUES (?, ?, ?, 'TENANT_ADMIN', 'ACTIVE', ?)",
                tenantId, req.adminUsername(), PasswordHasher.hash(req.adminPassword()), req.name() + "管理员");
        auditService.record(tenantId, actor(request), role(request), "POST", "/api/platform/tenants",
                200, "SUCCESS", "tenant provisioned", AuthFilter.clientIp(request));
        return ApiResponse.ok(Map.of("tenantId", tenantId, "status", "ACTIVE", "adminUsername", req.adminUsername()));
    }

    @PutMapping("/tenants/{tenantId}/status")
    public ApiResponse<Map<String, Object>> changeStatus(@PathVariable String tenantId,
                                                         @RequestBody TenantStatusRequest req,
                                                         HttpServletRequest request) {
        if (!"ACTIVE".equals(req.status()) && !"DISABLED".equals(req.status())) {
            throw BusinessException.badRequest("status 仅支持 ACTIVE / DISABLED");
        }
        if ("T-PLATFORM".equals(tenantId)) throw BusinessException.badRequest("平台管理租户不可停用");
        int updated = jdbc.update("UPDATE sys_tenant SET status = ? WHERE tenant_id = ?", req.status(), tenantId);
        if (updated == 0) throw BusinessException.notFound("租户不存在");
        // 停用后立即吊销该租户所有 refresh token
        if ("DISABLED".equals(req.status())) {
            var keys = authService.refreshKeysByTenant(tenantId);
            if (!keys.isEmpty()) authService.deleteRefreshKeys(keys);
        }
        auditService.record(tenantId, actor(request), role(request), "PUT",
                "/api/platform/tenants/" + tenantId + "/status", 200, "SUCCESS",
                "tenant status=" + req.status(), AuthFilter.clientIp(request));
        return ApiResponse.ok(Map.of("tenantId", tenantId, "status", req.status()));
    }

    @GetMapping("/audit-logs")
    public ApiResponse<List<Map<String, Object>>> auditLogs(@RequestParam(required = false) String tenantId,
                                                            @RequestParam(defaultValue = "50") int limit) {
        String target = tenantId == null || tenantId.isBlank() ? "T-PLATFORM" : tenantId;
        return ApiResponse.ok(auditService.list(target, limit));
    }

    private static String actor(HttpServletRequest request) {
        Principal p = SecurityContext.get();
        return p == null ? "platform-admin" : p.username();
    }

    private static String role(HttpServletRequest request) {
        Principal p = SecurityContext.get();
        return p == null ? "PLATFORM_ADMIN" : p.role();
    }
}
