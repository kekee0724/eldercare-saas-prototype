package com.eldercare;

import com.eldercare.service.SmsCodeService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 统一登录顺序真接口测试：先手机号+验证码身份验证，再选机构（默认最近、列表距离、切换隔离）。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class LoginOrderTest {
    private static final String PHONE = "13800000001";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper mapper;
    @Autowired StringRedisTemplate redis;

    private final Set<String> cleanKeys = new HashSet<>();

    @AfterEach
    void cleanRedis() {
        cleanKeys.forEach(key -> {
            redis.delete(key);
            redis.delete(key.replace(":code:", ":rate:"));
        });
        cleanKeys.clear();
    }

    private String postBody(String path, String payload) throws Exception {
        return mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(payload))
                .andReturn().getResponse().getContentAsString();
    }

    private JsonNode sendPhoneCode() throws Exception {
        cleanKeys.add(SmsCodeService.codeKey(SmsCodeService.PHONE_SCOPE, PHONE));
        String body = postBody("/api/auth/sms-code", "{\"phone\":\"" + PHONE + "\"}");
        return mapper.readTree(body).path("data");
    }

    private JsonNode verifyPhone(String code) throws Exception {
        String body = postBody("/api/auth/phone-verify",
                "{\"phone\":\"" + PHONE + "\",\"code\":\"" + code + "\"}");
        return mapper.readTree(body).path("data");
    }

    @Test
    void unverifiedPhoneCannotQueryOrganisationsOrSkipPhoneCode() throws Exception {
        // 未验手机号直接调机构接口：401 拒绝，不返回任何绑定机构或老人档案
        String denied = mockMvc.perform(get("/api/public/phone-binding").param("phone", PHONE))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        assertThat(denied).doesNotContain("boundTenants").doesNotContain("梁秀兰").doesNotContain("phoneVerifyToken");

        // 伪造凭证同样 401
        mockMvc.perform(get("/api/public/phone-binding").param("phone", PHONE)
                        .header("X-Phone-Verify-Token", "forged-token"))
                .andExpect(status().isUnauthorized());

        // 旧顺序：先选机构 + 手机号但无验证码验证凭证 → 400，无法绕过手机号验证
        String oldPhoneLogin = postBody("/api/auth/phone-login",
                "{\"tenantId\":\"T-DEMO-001\",\"phone\":\"" + PHONE + "\",\"code\":\"246810\"}");
        assertThat(mapper.readTree(oldPhoneLogin).path("code").asInt()).isNotEqualTo(0);
        String oldElderLogin = postBody("/api/auth/elder-login",
                "{\"tenantId\":\"T-DEMO-001\",\"phone\":\"" + PHONE + "\"}");
        assertThat(mapper.readTree(oldElderLogin).path("code").asInt()).isNotEqualTo(0);

        // 发码阶段不暴露机构选择信息
        JsonNode sms = sendPhoneCode();
        assertThat(sms.path("scope").asText()).isEqualTo("PHONE");
        assertThat(sms.path("phoneVerifiedStep").asText()).isEqualTo("PHONE_CODE_FIRST");
        assertThat(sms.has("tenantId")).isFalse();
        assertThat(sms.has("displayName")).isFalse();

        // 错误验证码拒绝，且正确验证码未被消费
        String wrong = postBody("/api/auth/phone-verify",
                "{\"phone\":\"" + PHONE + "\",\"code\":\"000000\"}");
        assertThat(mapper.readTree(wrong).path("code").asInt()).isEqualTo(400);
        JsonNode verified = verifyPhone(sms.path("demoCode").asText());
        assertThat(verified.path("verified").asBoolean()).isTrue();
        assertThat(verified.path("loginOrder").asText()).isEqualTo("PHONE_CODE_THEN_ORGANISATION");
        assertThat(verified.path("phoneVerifyToken").asText()).isNotBlank();
        assertThat(verified.path("defaultTenantId").asText()).isEqualTo("T-DEMO-001");
        assertThat(verified.path("tenants")).hasSize(2);

        // 同一验证码不能重复使用
        String replay = postBody("/api/auth/phone-verify",
                "{\"phone\":\"" + PHONE + "\",\"code\":\"" + sms.path("demoCode").asText() + "\"}");
        assertThat(mapper.readTree(replay).path("code").asInt()).isEqualTo(400);
    }

    @Test
    void verifiedPhoneListsNearestOrganisationsAndCrossPhoneQueryIsForbidden() throws Exception {
        String token = verifyPhone(sendPhoneCode().path("demoCode").asText()).path("phoneVerifyToken").asText();
        String body = mockMvc.perform(get("/api/public/phone-binding").param("phone", PHONE)
                        .header("X-Phone-Verify-Token", token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode binding = mapper.readTree(body).path("data");
        assertThat(binding.path("verifiedPhone").asBoolean()).isTrue();
        assertThat(binding.path("loginOrder").asText()).isEqualTo("PHONE_CODE_THEN_ORGANISATION");
        assertThat(binding.path("bound").asBoolean()).isTrue();
        assertThat(binding.path("defaultTenantId").asText()).isEqualTo("T-DEMO-001");
        assertThat(binding.path("tenants")).hasSize(2);
        assertThat(binding.path("tenants").get(0).path("tenantId").asText()).isEqualTo("T-DEMO-001");
        assertThat(binding.path("tenants").get(0).path("defaultTenant").asBoolean()).isTrue();
        assertThat(binding.path("tenants").get(0).has("distanceKm")).isTrue();
        assertThat(binding.path("tenants").get(1).path("tenantId").asText()).isEqualTo("T-DEMO-002");
        assertThat(binding.path("tenants").get(1).path("selectionHint").asText()).contains("km");

        // 已验证手机号与查询手机号不一致 → 403
        mockMvc.perform(get("/api/public/phone-binding").param("phone", "13900000000")
                        .header("X-Phone-Verify-Token", token))
                .andExpect(status().isForbidden());
    }

    @Test
    void verifiedPhoneLoginAndSwitchKeepTenantIsolation() throws Exception {
        String verifyToken = verifyPhone(sendPhoneCode().path("demoCode").asText()).path("phoneVerifyToken").asText();
        JsonNode first = mapper.readTree(postBody("/api/auth/elder-login",
                "{\"phoneVerifyToken\":\"" + verifyToken + "\"}")).path("data");
        String t1 = first.path("accessToken").asText();
        assertThat(first.path("tenantId").asText()).isEqualTo("T-DEMO-001");
        assertThat(first.path("role").asText()).isEqualTo("ELDER");
        assertThat(first.path("identity").asText()).isEqualTo("ELDER_SELF");
        assertThat(first.path("elderName").asText()).isEqualTo("梁秀兰");
        assertThat(first.path("loginOrder").asText()).isEqualTo("PHONE_CODE_THEN_ORGANISATION");

        // 机构 1 的真实血压 138/86，机构 2 的真实数据不同
        String bp1 = mockMvc.perform(get("/api/health/elder/1/latest-blood-pressure")
                        .header("Authorization", "Bearer " + t1))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(mapper.readTree(bp1).path("data").path("systolic").asInt()).isEqualTo(138);
        // ELDER 身份强制读取绑定长辈档案，篡改 elderUserId 也不能越权读取他人数据
        String bp1Spoof = mockMvc.perform(get("/api/health/elder/106/latest-blood-pressure")
                        .header("Authorization", "Bearer " + t1))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(mapper.readTree(bp1Spoof).path("data").path("systolic").asInt()).isEqualTo(138);

        // 未绑定机构拒绝
        mockMvc.perform(post("/api/auth/elder-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneVerifyToken\":\"" + verifyToken + "\",\"tenantId\":\"T-DEMO-003\"}"))
                .andExpect(status().isForbidden());

        // 切换至第二家机构：身份与健康数据随机构隔离
        String sw = mockMvc.perform(post("/api/auth/elder-switch-tenant")
                        .header("Authorization", "Bearer " + t1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"T-DEMO-002\",\"refreshToken\":\""
                                + first.path("refreshToken").asText() + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode switched = mapper.readTree(sw).path("data");
        assertThat(switched.path("tenantId").asText()).isEqualTo("T-DEMO-002");
        assertThat(switched.path("elderUserId").asLong()).isEqualTo(106L);
        String t2 = switched.path("accessToken").asText();
        String bp2 = mockMvc.perform(get("/api/health/elder/1/latest-blood-pressure")
                        .header("Authorization", "Bearer " + t2))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(mapper.readTree(bp2).path("data").path("systolic").asInt()).isNotEqualTo(138);
    }
}
