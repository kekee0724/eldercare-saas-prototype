package com.eldercare;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 生产级 SaaS 安全与隔离测试：JWT+Refresh、RBAC、tenant_id 强制拦截器、
 * 租户开通/停用、越权拒绝、审计日志脱敏、健康检查、CORS 白名单。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ProductionSecurityTest {
    private static final String ADMIN_TOKEN = "test-only-admin-token-not-used-in-production";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;

    private JsonNode login(String username, String password) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"%s"}
                                """.formatted(username, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).path("data");
    }

    private JsonNode demoLogin() throws Exception {
        return mapper.readTree(mockMvc.perform(post("/api/auth/demo-login"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
    }

    @Test
    void unauthenticatedRequestIsRejected() throws Exception {
        mockMvc.perform(get("/api/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer tampered.token.value"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
        mockMvc.perform(get("/api/users").header("X-Demo-Admin-Token", "wrong-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void jwtAndRefreshRotationWork() throws Exception {
        JsonNode pair = demoLogin();
        String access = pair.path("accessToken").asText();
        String refresh = pair.path("refreshToken").asText();
        assertThat(access.split("\\.")).hasSize(3);

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tenantId").value("T-DEMO-001"))
                .andExpect(jsonPath("$.data.role").value("STAFF"));

        JsonNode rotated = mapper.readTree(mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        assertThat(rotated.path("refreshToken").asText()).isNotEqualTo(refresh);

        // 旧 refresh token 立即作废
        mockMvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + rotated.path("accessToken").asText()))
                .andExpect(status().isOk());
    }

    @Test
    void rbacReadOnlyRoleAndDestructiveOperationsAreEnforced() throws Exception {
        String viewerAccess = login("viewer", "ElderView@2026").path("accessToken").asText();
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + viewerAccess))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/orders").header("Authorization", "Bearer " + viewerAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"familyUserId":2,"elderUserId":1,"serviceType":"助浴护理","timeSlot":"2026-12-31 09:00-10:00","address":"演示地址"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        String staffAccess = demoLogin().path("accessToken").asText();
        String created = mockMvc.perform(post("/api/users").header("Authorization", "Bearer " + staffAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"RBAC测试用户","role":"ELDER","contactCode":"DEMO-RBAC"}
                                """))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long id = mapper.readTree(created).path("data").path("id").asLong();

        mockMvc.perform(put("/api/users/{id}", id).header("Authorization", "Bearer " + staffAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"不应成功","role":"ELDER"}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/users/{id}", id).header("Authorization", "Bearer " + staffAccess))
                .andExpect(status().isForbidden());

        // 管理令牌放行管理类操作
        mockMvc.perform(delete("/api/users/{id}", id).header("X-Demo-Admin-Token", ADMIN_TOKEN))
                .andExpect(status().isOk());
    }

    @Test
    void tenantProvisionDisableAndCrossTenantIsolation() throws Exception {
        String tenantId = "T-TEST-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String adminUser = "admin_" + tenantId.substring(7).toLowerCase();
        String adminPass = "RealTenantPass2026!";

        // 平台开通真实租户
        mockMvc.perform(post("/api/platform/tenants").header("X-Demo-Admin-Token", ADMIN_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tenantId":"%s","name":"隔离测试真实租户","adminUsername":"%s","adminPassword":"%s"}
                                """.formatted(tenantId, adminUser, adminPass)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        String realAccess = login(adminUser, adminPass).path("accessToken").asText();
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + realAccess))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        // 行级过滤：按演示租户的用户 ID 查询返回 404
        mockMvc.perform(get("/api/users/1").header("Authorization", "Bearer " + realAccess))
                .andExpect(status().isNotFound());
        // 强制 tenant_id：JWT 租户与请求头不一致 → 403
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + realAccess)
                        .header("X-Tenant-Id", "T-DEMO-001"))
                .andExpect(status().isForbidden());
        // 平台接口对租户管理员拒绝
        mockMvc.perform(get("/api/platform/tenants").header("Authorization", "Bearer " + realAccess))
                .andExpect(status().isForbidden());

        // 真实租户写入的数据带真实 tenant_id，不污染演示租户
        mockMvc.perform(post("/api/users").header("Authorization", "Bearer " + realAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"真实租户老人","role":"ELDER","contactCode":"REAL-01"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tenantId").value(tenantId));
        String demoAccess = demoLogin().path("accessToken").asText();
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + demoAccess))
                .andExpect(jsonPath("$.data[?(@.name == '真实租户老人')]").isEmpty());

        // 停用真实租户 → 其 token 与 refresh 立即失效，演示租户不受影响
        mockMvc.perform(put("/api/platform/tenants/{tid}/status", tenantId)
                        .header("X-Demo-Admin-Token", ADMIN_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + realAccess))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("这个服务站暂时停止服务了")));
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + demoAccess))
                .andExpect(status().isOk());
    }

    @Test
    void auditLogCapturesActionsAndMasksSensitiveData() throws Exception {
        // 清理演示租户历史测试审计行（事务回滚，不影响真实数据）
        jdbc.update("DELETE FROM sys_audit_log WHERE tenant_id = 'T-DEMO-001'");
        String body = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"demo","password":"WrongPassword@2026"}
                                """))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("WrongPassword@2026");

        String access = demoLogin().path("accessToken").asText();
        mockMvc.perform(get("/api/system/isolation-check").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.demoTenant").value(true))
                .andExpect(jsonPath("$.data.tenantActive").value(true));

        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_audit_log WHERE tenant_id = 'T-DEMO-001'", Integer.class);
        assertThat(count).isGreaterThan(0);
        String allDetails = String.join("|", jdbc.queryForList(
                "SELECT detail FROM sys_audit_log WHERE tenant_id = 'T-DEMO-001'", String.class));
        assertThat(allDetails).doesNotContain("ElderDemo@2026").doesNotContain("WrongPassword@2026")
                .doesNotContain("Bearer ");
    }

    @Test
    void healthAndCorsWhitelistWork() throws Exception {
        String health = mockMvc.perform(get("/api/system/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("UP"))
                .andExpect(jsonPath("$.data.mysql").value("UP"))
                .andExpect(jsonPath("$.data.redis").value("UP"))
                .andReturn().getResponse().getContentAsString();
        assertThat(health).doesNotContain("tenantInterceptor").doesNotContain("JWT+Refresh");
        mockMvc.perform(get("/api/system/health?debug=1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tenantInterceptor").exists());

        mockMvc.perform(get("/api/system/ping")
                        .header("Origin", "https://eldercare.0520888.xyz"))
                .andExpect(header().string("Access-Control-Allow-Origin", "https://eldercare.0520888.xyz"));
        mockMvc.perform(get("/api/system/ping")
                        .header("Origin", "https://evil.example.com"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }
}
