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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 安伴终端「老人本人身份」绑定、真接口归属与租户隔离测试。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ElderIdentityTest {
    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper mapper;
    @Autowired StringRedisTemplate redis;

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
        String p = "138" + suffix + "000000";
        phones.add(p);
        return p;
    }

    private JsonNode elderLogin(String tenantId, String phone) throws Exception {
        tenants.add(tenantId);
        String code = mapper.readTree(mockMvc.perform(post("/api/auth/sms-code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"" + tenantId + "\",\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("data").path("demoCode").asText();
        String body = mockMvc.perform(post("/api/auth/elder-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"" + tenantId + "\",\"phone\":\"" + phone + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).path("data");
    }

    private JsonNode claims(String jwt) throws Exception {
        return mapper.readTree(new String(Base64.getUrlDecoder().decode(jwt.split("\\.")[1])));
    }

    @Test
    void elderSelfLoginBindsRealElderAndFamilyAndKeepsTenantIsolation() throws Exception {
        JsonNode data = elderLogin("T-DEMO-001", phone("01"));
        assertThat(data.path("role").asText()).isEqualTo("ELDER");
        assertThat(data.path("identity").asText()).isEqualTo("ELDER_SELF");
        assertThat(data.path("tenantId").asText()).isEqualTo("T-DEMO-001");
        assertThat(data.path("elderUserId").asLong()).isEqualTo(1L);
        assertThat(data.path("elderName").asText()).isEqualTo("梁秀兰");
        assertThat(data.path("familyUserId").asLong()).isEqualTo(2L);
        assertThat(data.path("familyName").asText()).isEqualTo("梁志远");
        JsonNode jwtClaims = claims(data.path("accessToken").asText());
        assertThat(jwtClaims.path("role").asText()).isEqualTo("ELDER");
        assertThat(jwtClaims.path("tid").asText()).isEqualTo("T-DEMO-001");

        String token = data.path("accessToken").asText();
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("ELDER"))
                .andExpect(jsonPath("$.data.elderUserId").value(1))
                .andExpect(jsonPath("$.data.elderName").value("梁秀兰"))
                .andExpect(jsonPath("$.data.familyName").value("梁志远"));

        // 即使客户端传入其他老人编号，后端仍强制返回绑定老人（梁秀兰）的真实记录
        mockMvc.perform(get("/api/health/records").param("elderUserId", "999")
                        .param("recordType", "BLOOD_PRESSURE")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].elderUserId").value(1))
                .andExpect(jsonPath("$.data[0].systolic").value(138))
                .andExpect(jsonPath("$.data[0].diastolic").value(86));
        mockMvc.perform(get("/api/health/elder/4/latest-blood-pressure")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.elderUserId").value(1))
                .andExpect(jsonPath("$.data.systolic").value(138))
                .andExpect(jsonPath("$.data.diastolic").value(86));

        // 语音助手同样只查绑定老人的血压
        mockMvc.perform(post("/api/voice/query")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"帮我查一下上次量的血压\",\"elderUserId\":999}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.answer").value(org.hamcrest.Matchers.containsString("138")))
                .andExpect(jsonPath("$.data.answer").value(org.hamcrest.Matchers.containsString("86")));

        // 老人本人身份不可写业务数据，也不可跨租户
        mockMvc.perform(post("/api/health/records")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"elderUserId\":1,\"recordType\":\"BLOOD_PRESSURE\",\"systolic\":120,\"diastolic\":80}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token)
                        .header("X-Tenant-Id", "T-DEMO-002"))
                .andExpect(status().isForbidden());

        // 另一演示租户的 elder-login 绑定顾秋兰/顾明轩，数据不串租户
        JsonNode other = elderLogin("T-DEMO-002", phone("02"));
        assertThat(other.path("elderUserId").asLong()).isEqualTo(101L);
        assertThat(other.path("elderName").asText()).isEqualTo("顾秋兰");
        assertThat(other.path("familyName").asText()).isEqualTo("顾明轩");
        mockMvc.perform(get("/api/health/elder/101/latest-blood-pressure")
                        .header("Authorization", "Bearer " + other.path("accessToken").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.elderUserId").value(101))
                .andExpect(jsonPath("$.data.systolic").value(120));
    }
}
