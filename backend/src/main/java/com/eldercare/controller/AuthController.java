package com.eldercare.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.security.AuditService;
import com.eldercare.security.AuthFilter;
import com.eldercare.security.AuthService;
import com.eldercare.security.Principal;
import com.eldercare.security.SecurityContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

/** JWT + Refresh 强鉴权入口。 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;
    private final AuditService auditService;

    public AuthController(AuthService authService, AuditService auditService) {
        this.authService = authService;
        this.auditService = auditService;
    }

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {}
    public record RefreshRequest(String refreshToken) {}

    @PostMapping("/login")
    public ApiResponse<Map<String, Object>> login(@jakarta.validation.Valid @RequestBody LoginRequest req,
                                                  HttpServletRequest request) {
        try {
            Map<String, Object> tokens = authService.login(req.username(), req.password());
            auditService.record((String) tokens.get("tenantId"), req.username(), (String) tokens.get("role"),
                    "POST", "/api/auth/login", 200, "SUCCESS", "login", AuthFilter.clientIp(request));
            return ApiResponse.ok(tokens);
        } catch (AuthService.AuthRejected ex) {
            auditService.record("T-DEMO-001", req.username(), null, "POST", "/api/auth/login",
                    ex.getCode(), "DENIED", ex.getMessage(), AuthFilter.clientIp(request));
            throw ex;
        }
    }

    @PostMapping("/demo-login")
    public ApiResponse<Map<String, Object>> demoLogin(HttpServletRequest request) {
        Map<String, Object> tokens = authService.demoLogin();
        auditService.record((String) tokens.get("tenantId"), "demo", "STAFF",
                "POST", "/api/auth/demo-login", 200, "SUCCESS", "demo login", AuthFilter.clientIp(request));
        return ApiResponse.ok(tokens);
    }

    @PostMapping("/refresh")
    public ApiResponse<Map<String, Object>> refresh(@RequestBody RefreshRequest req, HttpServletRequest request) {
        Map<String, Object> tokens = authService.refresh(req.refreshToken());
        auditService.record((String) tokens.get("tenantId"), (String) tokens.get("username"),
                (String) tokens.get("role"), "POST", "/api/auth/refresh", 200, "SUCCESS",
                "refresh token rotated", AuthFilter.clientIp(request));
        return ApiResponse.ok(tokens);
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(@RequestBody(required = false) RefreshRequest req) {
        authService.logout(req == null ? null : req.refreshToken());
        return ApiResponse.ok(null);
    }

    @GetMapping("/me")
    public ApiResponse<Map<String, Object>> me() {
        Principal p = SecurityContext.get();
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("tenantId", p.tenantId());
        info.put("username", p.username());
        info.put("role", p.role());
        info.put("demoAdminToken", p.demoAdminToken());
        return ApiResponse.ok(info);
    }
}
