package com.eldercare.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.security.AuditService;
import com.eldercare.security.AuthFilter;
import com.eldercare.security.AuthService;
import com.eldercare.security.Principal;
import com.eldercare.security.SecurityContext;
import com.eldercare.service.SmsCodeService;
import com.eldercare.service.WechatOAuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** JWT + Refresh 强鉴权入口，及演示手机号验证码登录与微信演示绑定预览。 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;
    private final AuditService auditService;
    private final SmsCodeService smsCodeService;
    private final WechatOAuthService wechatOAuthService;

    public AuthController(AuthService authService, AuditService auditService,
                          SmsCodeService smsCodeService, WechatOAuthService wechatOAuthService) {
        this.authService = authService;
        this.auditService = auditService;
        this.smsCodeService = smsCodeService;
        this.wechatOAuthService = wechatOAuthService;
    }

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {}
    public record RefreshRequest(String refreshToken) {}
    public record SmsCodeRequest(@NotBlank String phone, String tenantId) {}
    public record PhoneVerifyRequest(@NotBlank String phone, @NotBlank String code) {}
    public record PhoneLoginRequest(String phoneVerifyToken, String tenantId, String phone, String code) {}
    public record ElderLoginRequest(String phoneVerifyToken, String tenantId, String phone, String code) {}
    public record ElderSwitchTenantRequest(@NotBlank String tenantId, String refreshToken) {}
    public record WechatDemoBindRequest(@NotBlank String tenantId, @NotBlank String phone,
                                        @NotBlank String code, String nickname) {}
    public record WechatBindRequest(String code, String openid, String unionid) {}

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

    @PostMapping("/sms-code")
    public ApiResponse<Map<String, Object>> smsCode(@jakarta.validation.Valid @RequestBody SmsCodeRequest req) {
        if (req.tenantId() == null || req.tenantId().isBlank()) {
            return ApiResponse.ok(smsCodeService.sendCodeForPhone(req.phone()));
        }
        return ApiResponse.ok(smsCodeService.sendCode(req.tenantId(), req.phone()));
    }

    /** 统一登录第 1 步：仅凭手机号 + 验证码完成身份验证，签发短时效凭证并带出绑定机构列表。 */
    @PostMapping("/phone-verify")
    public ApiResponse<Map<String, Object>> phoneVerify(@jakarta.validation.Valid @RequestBody PhoneVerifyRequest req,
                                                        @RequestParam(required = false) Double lat,
                                                        @RequestParam(required = false) Double lng,
                                                        HttpServletRequest request) {
        Map<String, Object> data = authService.verifyPhoneAndIssueToken(req.phone(), req.code(), lat, lng);
        auditService.record(String.valueOf(data.getOrDefault("tenantId", "T-DEMO-001")),
                String.valueOf(data.get("maskedPhone")), "PHONE_VERIFIED", "POST", "/api/auth/phone-verify",
                200, "SUCCESS", "phone verified before organisation selection", AuthFilter.clientIp(request));
        return ApiResponse.ok(data);
    }

    @PostMapping("/phone-login")
    public ApiResponse<Map<String, Object>> phoneLogin(@RequestBody PhoneLoginRequest req,
                                                       HttpServletRequest request) {
        Map<String, Object> tokens;
        if (req.phoneVerifyToken() != null && !req.phoneVerifyToken().isBlank()) {
            tokens = authService.phoneLoginWithVerifiedToken(req.phoneVerifyToken(), req.tenantId(), null, null);
        } else {
            if (req.tenantId() == null || req.phone() == null || req.code() == null) {
                throw com.eldercare.common.BusinessException.badRequest("请先输入手机号并完成验证码验证，再选择机构");
            }
            tokens = authService.phoneLogin(req.tenantId(), req.phone(), req.code());
        }
        auditService.record((String) tokens.get("tenantId"), (String) tokens.get("username"),
                (String) tokens.get("role"), "POST", "/api/auth/phone-login", 200, "SUCCESS",
                "demo phone code login", AuthFilter.clientIp(request));
        return ApiResponse.ok(tokens);
    }

    /** 安伴终端老人本人身份登录：第 1 步手机号验证后，按所选机构或默认最近机构签发身份令牌。 */
    @PostMapping("/elder-login")
    public ApiResponse<Map<String, Object>> elderLogin(@RequestBody ElderLoginRequest req,
                                                       @RequestParam(required = false) Double lat,
                                                       @RequestParam(required = false) Double lng,
                                                       HttpServletRequest request) {
        Map<String, Object> tokens;
        if (req.phoneVerifyToken() != null && !req.phoneVerifyToken().isBlank()) {
            tokens = authService.elderLoginWithVerifiedToken(req.phoneVerifyToken(), req.tenantId(), lat, lng);
        } else {
            if (req.phone() == null || req.code() == null) {
                throw com.eldercare.common.BusinessException.badRequest("请先输入手机号并完成验证码验证，再选择机构");
            }
            tokens = authService.elderLogin(req.tenantId(), req.phone(), req.code(), lat, lng);
        }
        auditService.record((String) tokens.get("tenantId"), (String) tokens.get("username"),
                (String) tokens.get("role"), "POST", "/api/auth/elder-login", 200, "SUCCESS",
                "elder self identity login", AuthFilter.clientIp(request));
        return ApiResponse.ok(tokens);
    }

    /** 安伴老人本人身份切换已绑定机构：重新签发新租户令牌，身份/健康/通话随机构隔离。 */
    @PostMapping("/elder-switch-tenant")
    public ApiResponse<Map<String, Object>> elderSwitchTenant(
            @jakarta.validation.Valid @RequestBody ElderSwitchTenantRequest req,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng,
            HttpServletRequest request) {
        Map<String, Object> tokens = authService.switchElderTenant(req.tenantId(), req.refreshToken(), lat, lng);
        auditService.record((String) tokens.get("tenantId"), (String) tokens.get("username"), "ELDER",
                "POST", "/api/auth/elder-switch-tenant", 200, "SUCCESS",
                "elder tenant switch from " + tokens.get("switchedFrom"), AuthFilter.clientIp(request));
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
    public ApiResponse<Map<String, Object>> me(@RequestParam(required = false) Double lat,
                                               @RequestParam(required = false) Double lng) {
        Principal p = SecurityContext.get();
        Map<String, Object> info = authService.tenantDisplay(p.tenantId());
        info.put("username", p.username());
        info.put("role", p.role());
        info.put("demoAdminToken", p.demoAdminToken());
        info.putAll(authService.elderProfileFor(p.tenantId()));
        if ("ELDER".equals(p.role()) && info.get("elderUserId") instanceof Number n) {
            List<String> phones = authService.phonesForElder(p.tenantId(), n.longValue());
            if (!phones.isEmpty()) {
                Map<String, Object> binding = authService.phoneBinding(phones.get(0), lat, lng);
                info.put("boundTenants", binding.get("tenants"));
                info.put("defaultTenantId", binding.get("defaultTenantId"));
                info.put("nearestTenantId", binding.get("nearestTenantId"));
                info.putAll(com.eldercare.service.TenantDistanceService.locationInfo(
                        com.eldercare.service.TenantDistanceService.resolve(lat, lng)));
            }
        }
        return ApiResponse.ok(info);
    }

    /** 微信登录真实状态：明确未接通，列出所需资质与预留字段。 */
    @GetMapping("/wechat/status")
    public ApiResponse<Map<String, Object>> wechatStatus() {
        return ApiResponse.ok(wechatOAuthService.status());
    }

    /** 演示绑定流程预览：复用演示验证码确认机构与手机号，不签发 JWT、不伪造微信身份。 */
    @PostMapping("/wechat/demo-bind")
    public ApiResponse<Map<String, Object>> wechatDemoBind(
            @jakarta.validation.Valid @RequestBody WechatDemoBindRequest req) {
        Map<String, Object> dir = smsCodeService.requirePublicDemoTenant(req.tenantId());
        smsCodeService.verifyCode(req.tenantId(), req.phone(), req.code());
        String suffix = req.phone().substring(7);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("connected", false);
        result.put("demoOnly", true);
        result.put("stage", "DEMO_BINDING_PREVIEW");
        result.put("tenantId", req.tenantId());
        result.put("displayName", dir.get("display_name"));
        result.put("maskedPhone", req.phone().substring(0, 3) + "****" + suffix);
        result.put("wechatOpenid", "DEMO_OPENID_" + req.tenantId() + "_" + suffix);
        result.put("wechatUnionid", "DEMO_UNIONID_" + req.tenantId() + "_" + suffix);
        result.put("reservedAccountFields", new String[]{"wechat_openid", "wechat_unionid"});
        result.put("notice", "这是演示绑定流程预览，未调用微信开放平台，也未获取真实微信身份；"
                + "真实微信登录需微信开放平台资质与 AppID 审核。");
        return ApiResponse.ok(result);
    }

    /** 真实微信绑定接口骨架（需已认证 JWT），未接通时返回 501，不写入伪造 openid。 */
    @PostMapping("/wechat/bind")
    public ApiResponse<Map<String, Object>> wechatBind(@RequestBody(required = false) WechatBindRequest req) {
        Principal p = SecurityContext.get();
        wechatOAuthService.bindAccount(p.tenantId(), p.username(),
                req == null ? null : req.openid(), req == null ? null : req.unionid());
        return ApiResponse.ok(wechatOAuthService.status());
    }
}
