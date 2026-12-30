package com.eldercare.security;

import com.eldercare.common.ApiResponse;
import com.eldercare.config.TenantContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * 强鉴权过滤器：JWT + tenant_id 强制绑定 + RBAC + 演示管理员 token。
 * 客户端 X-Tenant-Id 头只能与 JWT 租户一致，否则 403；绝不作为身份来源。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class AuthFilter extends OncePerRequestFilter {
    private static final Set<String> PUBLIC_PATHS = Set.of(
            "/api/system/ping", "/api/system/health",
            "/api/auth/login", "/api/auth/refresh", "/api/auth/demo-login",
            "/api/auth/sms-code", "/api/auth/phone-verify", "/api/auth/phone-login", "/api/auth/elder-login",
            "/api/auth/wechat/status", "/api/auth/wechat/demo-bind",
            "/api/public/tenant-types", "/api/public/tenants", "/api/public/phone-binding");

    private final JwtService jwt;
    private final AuthService authService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public AuthFilter(JwtService jwt, AuthService authService, AuditService auditService, ObjectMapper objectMapper) {
        this.jwt = jwt;
        this.authService = authService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String path = request.getRequestURI();
        String method = request.getMethod();
        String ip = clientIp(request);
        String requestedTenant = request.getHeader("X-Tenant-Id");
        try {
            if (PUBLIC_PATHS.contains(path) || path.startsWith("/api/app-versions/")) {
                TenantContext.set(authService.defaultTenant());
                SecurityContext.set(null);
                chain.doFilter(request, response);
                return;
            }
            String authorization = request.getHeader("Authorization");
            String adminToken = request.getHeader("X-Demo-Admin-Token");
            Principal principal;
            boolean viaAdminToken = false;
            if (adminToken != null && authService.matchesDemoAdminToken(adminToken)) {
                // 显式管理令牌优先：用于敏感/破坏性管理操作
                String tenantId = requestedTenant != null ? requestedTenant : authService.defaultTenant();
                if (!authService.isTenantActive(tenantId)) throw new AuthService.AuthRejected(403, "目标租户不存在或已停用");
                principal = new Principal(tenantId, "platform-admin", "PLATFORM_ADMIN", Set.of(), true, ip);
                viaAdminToken = true;
            } else if (authorization != null && authorization.startsWith("Bearer ")) {
                JsonNode claims = jwt.verify(authorization.substring(7).trim());
                if (claims == null) throw new AuthService.AuthRejected(401, "access token 无效或已过期");
                String tenantId = claims.path("tid").asText();
                String username = claims.path("sub").asText();
                String role = claims.path("role").asText();
                if (!authService.isTenantActive(tenantId)) throw new AuthService.AuthRejected(403, AuthService.TENANT_DISABLED_MESSAGE);
                if (!isAccountActive(username, tenantId)) throw new AuthService.AuthRejected(401, "账号已停用");
                Long elderUserId = claims.has("euid") && !claims.get("euid").isNull()
                        ? claims.get("euid").asLong() : null;
                principal = new Principal(tenantId, username, role, Set.of(), false, ip, elderUserId);
            } else {
                throw new AuthService.AuthRejected(401, "未认证：需要 Bearer JWT 或有效的管理令牌");
            }

            // tenant_id 强制一致性：禁止 JWT 主体通过请求头越权切换到其它租户
            if (requestedTenant != null && !requestedTenant.isBlank()
                    && !requestedTenant.equals(principal.tenantId()) && !viaAdminToken) {
                auditService.record(principal.tenantId(), principal.username(), principal.role(),
                        method, path, 403, "DENIED", "tenant header mismatch", ip);
                throw new AuthService.AuthRejected(403, "越权拒绝：X-Tenant-Id 与已认证租户不一致");
            }
            if (!viaAdminToken) {
                checkRbac(principal, method, path);
            }
            TenantContext.set(principal.tenantId());
            SecurityContext.set(principal);
            try {
                chain.doFilter(request, response);
            } finally {
                if (!"GET".equalsIgnoreCase(method) && !"OPTIONS".equalsIgnoreCase(method)) {
                    auditService.record(principal.tenantId(), principal.username(), principal.role(),
                            method, path, response.getStatus(), "SUCCESS", "authorized write", ip);
                }
            }
        } catch (AuthService.AuthRejected ex) {
            auditService.record(TenantContext.get(), "anonymous", null, method, path, ex.getCode(),
                    "DENIED", ex.getMessage(), ip);
            writeReject(response, ex.getCode(), ex.getMessage());
        } finally {
            TenantContext.clear();
            SecurityContext.clear();
        }
    }

    private boolean isAccountActive(String username, String tenantId) {
        var rows = authService.accountStatus(username, tenantId);
        return rows.size() == 1 && "ACTIVE".equals(rows.get(0));
    }

    private void checkRbac(Principal p, String method, String path) {
        // 管理类破坏性接口（用户/订单/健康/设备的删除与批量改写）要求平台管理员或管理令牌；
        // 业务取消预约等 DELETE 仍要求已认证 STAFF/TENANT_ADMIN/PLATFORM_ADMIN，VIEWER 一律拒绝。
        boolean destructive = (path.startsWith("/api/users/") || path.startsWith("/api/orders/")
                || path.startsWith("/api/health/") || path.startsWith("/api/iot/"))
                && ("DELETE".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method));
        if (path.startsWith("/api/platform/")) {
            if (!p.hasRole("PLATFORM_ADMIN")) throw new AuthService.AuthRejected(403, "越权拒绝：仅平台管理员可访问租户管理接口");
            return;
        }
        if (destructive) {
            if (!p.hasRole("PLATFORM_ADMIN")) throw new AuthService.AuthRejected(403, "越权拒绝：管理类写操作需要平台管理员权限或管理令牌");
            return;
        }
        if (p.hasRole("ELDER")) {
            // 老人本人身份：允许只读查询、语音助手与亲情通话演示记录确认，禁止执行业务写操作
            if ("GET".equalsIgnoreCase(method)
                    || "/api/voice/query".equals(path)
                    || "/api/voice/asr".equals(path)
                    || "/api/auth/elder-switch-tenant".equals(path)
                    || "/api/family/calls".equals(path)) return;
            throw new AuthService.AuthRejected(403, "越权拒绝：长辈本人身份仅可查询本人健康、语音助手与亲情通话演示");
        }
        if (!"GET".equalsIgnoreCase(method) && !p.hasRole("STAFF", "TENANT_ADMIN", "PLATFORM_ADMIN")) {
            throw new AuthService.AuthRejected(403, "越权拒绝：只读角色不能执行写操作");
        }
    }

    public static String clientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) return xff.split(",")[0].trim();
        return request.getRemoteAddr();
    }

    private void writeReject(HttpServletResponse response, int code, String message) throws IOException {
        response.setStatus(code);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(), ApiResponse.fail(code, LogSanitizer.mask(message)));
    }
}
