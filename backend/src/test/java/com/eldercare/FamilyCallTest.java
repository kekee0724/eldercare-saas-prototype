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

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 安伴亲情通话：多位演示家属列表、防误触演示通话落库与租户/归属隔离测试。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class FamilyCallTest {
    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper mapper;
    @Autowired StringRedisTemplate redis;
    @Autowired JdbcTemplate jdbc;

    private final List<String> phones = new ArrayList<>();
    private final List<String> tenants = new ArrayList<>();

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

    private String phone() {
        String p = "138" + String.format("%08d", Math.abs(System.nanoTime()) % 100_000_000L);
        phones.add(p);
        return p;
    }

    private String elderLogin(String tenantId, String phone) throws Exception {
        tenants.add(tenantId);
        phones.add(phone);
        String code = mapper.readTree(mockMvc.perform(post("/api/auth/sms-code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"" + tenantId + "\",\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("data").path("demoCode").asText();
        return mapper.readTree(mockMvc.perform(post("/api/auth/elder-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"" + tenantId + "\",\"phone\":\"" + phone + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("data").path("accessToken").asText();
    }

    @Test
    void elderSelfCanSelectMultipleDemoFamilyAndRecordDemoCall() throws Exception {
        String token = elderLogin("T-DEMO-001", phone());

        // 老人本人身份查询联系人时忽略客户端传入的其他老人编号，强制绑定梁秀兰
        String contactsJson = mockMvc.perform(get("/api/family/contacts")
                        .param("elderUserId", "999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.elderUserId").value(1))
                .andExpect(jsonPath("$.data.elderName").value("梁秀兰"))
                .andExpect(jsonPath("$.data.rtcConnected").value(false))
                .andExpect(jsonPath("$.data.publicFieldsOnly").value(true))
                .andReturn().getResponse().getContentAsString();
        JsonNode items = mapper.readTree(contactsJson).path("data").path("items");
        assertThat(items.size()).isGreaterThanOrEqualTo(3);
        assertThat(items.toString()).contains("梁志远", "儿子", "梁秀英", "女儿", "梁晓梅", "孙女", "演示");
        assertThat(items.toString()).doesNotMatch("1[3-9]\\d{9}");

        int contactId = 0;
        for (JsonNode item : items) {
            if ("梁秀英".equals(item.path("name").asText())) contactId = item.path("id").asInt();
        }
        assertThat(contactId).isPositive();

        String callJson = mockMvc.perform(post("/api/family/calls")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"elderUserId\":999,\"contactId\":" + contactId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.connected").value(false))
                .andExpect(jsonPath("$.data.rtcConnected").value(false))
                .andExpect(jsonPath("$.data.record.familyName").value("梁秀英"))
                .andExpect(jsonPath("$.data.record.relation").value("女儿"))
                .andExpect(jsonPath("$.data.record.status").value("DEMO_PLACEHOLDER"))
                .andReturn().getResponse().getContentAsString();
        assertThat(mapper.readTree(callJson).path("data").path("notice").asText()).contains("RTC 未接通");

        mockMvc.perform(get("/api/family/calls")
                        .param("elderUserId", "999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].familyName").value("梁秀英"))
                .andExpect(jsonPath("$.data.items[0].relation").value("女儿"))
                .andExpect(jsonPath("$.data.items[0].status").value("DEMO_PLACEHOLDER"));
    }

    @Test
    void familyCallRejectsOtherElderContactCrossTenantAndAnonymous() throws Exception {
        String token = elderLogin("T-DEMO-001", phone());
        jdbc.update("""
                INSERT IGNORE INTO family_contact
                  (id, elder_user_id, family_user_id, relation, contact_code, demo_tag, sort_order, tenant_id)
                VALUES (9901, 4, 7, '演示关系', 'DEMO-F-990', '演示', 99, 'T-DEMO-001')
                """);

        mockMvc.perform(post("/api/family/calls")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"elderUserId\":1,\"contactId\":9901}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/family/contacts")
                        .header("Authorization", "Bearer " + token)
                        .header("X-Tenant-Id", "T-DEMO-002"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/family/calls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"elderUserId\":1,\"contactId\":1}"))
                .andExpect(status().isUnauthorized());
    }
}
