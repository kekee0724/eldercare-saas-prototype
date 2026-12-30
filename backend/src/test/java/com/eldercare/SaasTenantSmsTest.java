package com.eldercare;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 多租户公开目录、手机号验证码登录、真隔离、停用与微信演示绑定预览测试。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SaasTenantSmsTest {
    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper mapper;
    @Autowired StringRedisTemplate redis;
    @Autowired JdbcTemplate jdbc;

    private final List<String> phones = new java.util.ArrayList<>();
    private final List<String> tenants = new java.util.ArrayList<>();

    @AfterEach
    void cleanRedis() {
        for (String phone : phones) {
            for (String tenant : tenants) {
                redis.delete(com.eldercare.service.SmsCodeService.codeKey(tenant, phone));
                redis.delete(com.eldercare.service.SmsCodeService.rateKey(tenant, phone));
            }
        }
        phones.clear();
        tenants.clear();
    }

    private String phone(String suffix) {
        String p = "1380000" + suffix;
        phones.add(p);
        return p;
    }

    private JsonNode sendCode(String tenantId, String phone) throws Exception {
        tenants.add(tenantId);
        return mapper.readTree(mockMvc.perform(post("/api/auth/sms-code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"" + tenantId + "\",\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
    }

    private JsonNode phoneLogin(String tenantId, String phone, String code) throws Exception {
        return mapper.readTree(mockMvc.perform(post("/api/auth/phone-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"" + tenantId + "\",\"phone\":\"" + phone + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
    }

    private JsonNode claims(String jwt) throws Exception {
        String payload = new String(Base64.getUrlDecoder().decode(jwt.split("\\.")[1]));
        return mapper.readTree(payload);
    }

    @Test
    void publicTenantTypesAndDirectoryAreReadOnlyAndPrivacySafe() throws Exception {
        String typesBody = mockMvc.perform(get("/api/public/tenant-types"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publicReadOnly").value(true))
                .andExpect(jsonPath("$.data.items.length()").value(3))
                .andReturn().getResponse().getContentAsString();
        assertThat(typesBody).contains("社区养老站", "养老机构", "居家服务商");

        String body = mockMvc.perform(get("/api/public/tenants"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publicFieldsOnly").value(true))
                .andExpect(jsonPath("$.data.items[?(@.tenantId=='T-DEMO-001')].tenantTypeName").value(
                        org.hamcrest.Matchers.hasItem("社区养老站")))
                .andExpect(jsonPath("$.data.items[?(@.tenantId=='T-DEMO-DISABLED')].status").value(
                        org.hamcrest.Matchers.hasItem("DISABLED")))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).contains("T-DEMO-001", "T-DEMO-002", "T-DEMO-003", "T-DEMO-DISABLED")
                .doesNotContain("contactName", "contact_name", "password_hash", "JWT_SECRET", "127.0.0.1", "3306", "6380");

        mockMvc.perform(get("/api/public/tenants").param("type", "CARE_FACILITY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1));
        mockMvc.perform(get("/api/public/tenants").param("type", "INVALID"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void twoDemoTenantsHaveRealIsolatedDataAndJwtBinding() throws Exception {
        String p1 = phone("1111");
        String p2 = phone("2222");
        String p3 = phone("3333");
        JsonNode sent1 = sendCode("T-DEMO-001", p1);
        JsonNode sent2 = sendCode("T-DEMO-002", p2);
        JsonNode sent3 = sendCode("T-DEMO-003", p3);
        assertThat(sent1.path("demoCode").asText()).isEqualTo("246810");
        assertThat(sent2.path("smsProvider").asText()).isEqualTo("DEMO_FIXED_CODE");

        JsonNode login1 = phoneLogin("T-DEMO-001", p1, "246810");
        JsonNode login2 = phoneLogin("T-DEMO-002", p2, "246810");
        JsonNode login3 = phoneLogin("T-DEMO-003", p3, "246810");
        String token1 = login1.path("accessToken").asText();
        String token2 = login2.path("accessToken").asText();
        String token3 = login3.path("accessToken").asText();
        assertThat(claims(token1).path("tid").asText()).isEqualTo("T-DEMO-001");
        assertThat(claims(token1).path("role").asText()).isEqualTo("STAFF");
        assertThat(claims(token2).path("tid").asText()).isEqualTo("T-DEMO-002");
        assertThat(claims(token2).path("role").asText()).isEqualTo("STAFF");

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tenantId").value("T-DEMO-002"))
                .andExpect(jsonPath("$.data.tenantName").value("康宁养老机构"))
                .andExpect(jsonPath("$.data.tenantTypeName").value("养老机构"))
                .andExpect(jsonPath("$.data.role").value("STAFF"));

        String users1 = mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + token1))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String users2 = mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + token2))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String users3 = mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + token3))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(users1).contains("\"name\":\"演示老人甲\"", "DEMO-E-001").doesNotContain("DEMO2-E-001");
        assertThat(users2).contains("\"name\":\"康宁演示老人甲\"", "DEMO2-E-001").doesNotContain("DEMO-E-001");
        assertThat(mapper.readTree(users3).path("data")).isEmpty();

        String bp1 = mockMvc.perform(get("/api/health/elder/1/latest-blood-pressure")
                        .header("Authorization", "Bearer " + token1))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String bp2 = mockMvc.perform(get("/api/health/elder/101/latest-blood-pressure")
                        .header("Authorization", "Bearer " + token2))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String orders1 = mockMvc.perform(get("/api/orders").header("Authorization", "Bearer " + token1))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String orders2 = mockMvc.perform(get("/api/orders").header("Authorization", "Bearer " + token2))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(bp1).contains("\"tenantId\":\"T-DEMO-001\"");
        assertThat(bp2).contains("\"tenantId\":\"T-DEMO-002\"", "\"systolic\":120");
        assertThat(bp1).doesNotContain("\"systolic\":120");
        assertThat(orders1).contains("EC-20261230-0001").doesNotContain("EC2-20261230-0001");
        assertThat(orders2).contains("EC2-20261230-0001").doesNotContain("EC-20261230-0001");

        // 跨租户按 ID 404；JWT 与 X-Tenant-Id 不一致 403
        mockMvc.perform(get("/api/users/1").header("Authorization", "Bearer " + token2))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/users/101").header("Authorization", "Bearer " + token1))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + token2)
                        .header("X-Tenant-Id", "T-DEMO-001"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void smsCodeRateLimitAndWrongAttemptsAreReal() throws Exception {
        String phone = phone("4444");
        String tenant = "T-DEMO-002";
        sendCode(tenant, phone);
        String key = com.eldercare.service.SmsCodeService.codeKey(tenant, phone);
        assertThat(redis.hasKey(key)).isTrue();
        Long ttl = redis.getExpire(key);
        assertThat(ttl).isGreaterThan(0).isLessThanOrEqualTo(300);

        // 同手机号 60 秒最多 3 次发码，第 4 次 429
        sendCode(tenant, phone);
        sendCode(tenant, phone);
        mockMvc.perform(post("/api/auth/sms-code").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"" + tenant + "\",\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isTooManyRequests());

        // 错码真实拒绝并累计次数，达到 5 次后作废旧码
        for (int i = 1; i <= 4; i++) {
            mockMvc.perform(post("/api/auth/phone-login").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"tenantId\":\"" + tenant + "\",\"phone\":\"" + phone + "\",\"code\":\"000000\"}"))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(post("/api/auth/phone-login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"" + tenant + "\",\"phone\":\"" + phone + "\",\"code\":\"000000\"}"))
                .andExpect(status().isTooManyRequests());
        assertThat(redis.hasKey(key)).isFalse();
    }

    @Test
    void smsCodeExpiryAndCorrectCodeLoginAreReal() throws Exception {
        String phone = phone("4445");
        String tenant = "T-DEMO-002";
        sendCode(tenant, phone);
        String key = com.eldercare.service.SmsCodeService.codeKey(tenant, phone);
        assertThat(redis.hasKey(key)).isTrue();

        // Redis 键过期（TTL 归零）后真实返回过期提示
        redis.expire(key, java.time.Duration.ofSeconds(0));
        mockMvc.perform(post("/api/auth/phone-login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"" + tenant + "\",\"phone\":\"" + phone + "\",\"code\":\"246810\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("验证码已过期")));

        sendCode(tenant, phone);
        phoneLogin(tenant, phone, "246810");
    }

    @Test
    void disabledTenantRejectsCodeAndExistingTokenWithElderFriendlyMessage() throws Exception {
        String phone = phone("5555");
        tenants.add("T-DEMO-DISABLED");
        String body = mockMvc.perform(post("/api/auth/sms-code").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"T-DEMO-DISABLED\",\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("这个服务站暂时停止服务了，请联系社区工作人员"))
                .andReturn().getResponse().getContentAsString();
        assertThat(mapper.readTree(body).path("message").asText())
                .doesNotContain("127.0.0.1", "8081", "Redis", "MySQL", "JWT", "403");

        // 平台停用 T-DEMO-003 后，已签发 token 立即 403；演示主租户不受影响
        String p3 = phone("6666");
        JsonNode login3 = phoneLogin("T-DEMO-003", p3, sendCode("T-DEMO-003", p3).path("demoCode").asText());
        String token3 = login3.path("accessToken").asText();
        String demoToken = mapper.readTree(mockMvc.perform(post("/api/auth/demo-login"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data").path("accessToken").asText();

        jdbc.update("UPDATE sys_tenant SET status='DISABLED' WHERE tenant_id='T-DEMO-003'");
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + token3))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("这个服务站暂时停止服务了，请联系社区工作人员"));
        mockMvc.perform(get("/api/system/tenant").header("Authorization", "Bearer " + demoToken))
                .andExpect(status().isOk());
    }

    @Test
    void wechatLoginIsHonestDemoBindingPreviewWithReservedSkeleton() throws Exception {
        String body = mockMvc.perform(get("/api/auth/wechat/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.connected").value(false))
                .andExpect(jsonPath("$.data.mode").value("DEMO_BINDING_PREVIEW"))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).contains("wechat_openid", "wechat_unionid", "AppID");

        String phone = phone("7777");
        String tenant = "T-DEMO-001";
        sendCode(tenant, phone);
        String preview = mockMvc.perform(post("/api/auth/wechat/demo-bind")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"" + tenant + "\",\"phone\":\"" + phone
                                + "\",\"code\":\"246810\",\"nickname\":\"演示用户\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.connected").value(false))
                .andExpect(jsonPath("$.data.demoOnly").value(true))
                .andExpect(jsonPath("$.data.accessToken").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        assertThat(preview).contains("DEMO_OPENID_", "DEMO_UNIONID_", "未调用微信开放平台");

        String token = phoneLogin(tenant, phone, sendCode(tenant, phone).path("demoCode").asText())
                .path("accessToken").asText();
        mockMvc.perform(post("/api/auth/wechat/bind").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"demo\",\"openid\":\"fake\",\"unionid\":\"fake\"}"))
                .andExpect(status().isNotImplemented())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("尚未接通")));
    }
}
