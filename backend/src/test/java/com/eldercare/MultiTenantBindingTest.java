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
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 老人多机构绑定/切换与家属多机构下单、订单与护工任务机构隔离测试。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class MultiTenantBindingTest {
    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper mapper;
    @Autowired StringRedisTemplate redis;

    private final Set<String> codeKeys = new HashSet<>();

    @AfterEach
    void cleanRedis() {
        codeKeys.forEach(key -> {
            redis.delete(key);
            redis.delete(key.replace(":code:", ":rate:"));
        });
        codeKeys.clear();
    }

    private String smsCode(String tenantId, String phone) throws Exception {
        String key = "eldercare:sms:code:" + tenantId + ":" + phone;
        codeKeys.add(key);
        String body = mockMvc.perform(post("/api/auth/sms-code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"" + tenantId + "\",\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).path("data").path("demoCode").asText();
    }

    private JsonNode elderLogin(String tenantId, String phone) throws Exception {
        String code = smsCode(tenantId == null ? "T-DEMO-001" : tenantId, phone);
        String payload = "{\"phone\":\"" + phone + "\",\"code\":\"" + code + "\"}"
                + (tenantId == null ? "" : ",\"tenantId\":\"" + tenantId + "\"");
        String body = mockMvc.perform(post("/api/auth/elder-login")
                        .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).path("data");
    }

    /** 先手机号+验证码完成身份验证，返回第 2 步机构查询凭证。 */
    private String phoneVerifyToken(String phone) throws Exception {
        String key = "eldercare:sms:code:PHONE:" + phone;
        codeKeys.add(key);
        String code = mapper.readTree(mockMvc.perform(post("/api/auth/sms-code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("data").path("demoCode").asText();
        String body = mockMvc.perform(post("/api/auth/phone-verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).path("data").path("phoneVerifyToken").asText();
    }

    private JsonNode claims(String jwt) throws Exception {
        return mapper.readTree(new String(Base64.getUrlDecoder().decode(jwt.split("\\.")[1])));
    }

    private Set<Long> ids(String url, String token) throws Exception {
        String body = mockMvc.perform(get(url).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Set<Long> result = new HashSet<>();
        for (JsonNode n : mapper.readTree(body).path("data")) result.add(n.path("id").asLong());
        return result;
    }

    private JsonNode switchTenant(String token, String tenantId, String refreshToken) throws Exception {
        String body = mockMvc.perform(post("/api/auth/elder-switch-tenant")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"" + tenantId + "\",\"refreshToken\":\""
                                + (refreshToken == null ? "" : refreshToken) + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).path("data");
    }

    @Test
    void elderPhoneBindingListsBothOrganisationsWithLastUsedDefault() throws Exception {
        JsonNode binding = mapper.readTree(mockMvc.perform(get("/api/public/phone-binding")
                        .param("phone", "13800000001")
                        .header("X-Phone-Verify-Token", phoneVerifyToken("13800000001")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.bound").value(true))
                .andReturn().getResponse().getContentAsString()).path("data");
        assertThat(binding.path("tenants")).hasSize(2);
        assertThat(binding.path("tenantId").asText()).isEqualTo("T-DEMO-001");
        assertThat(binding.path("tenants").get(0).path("tenantId").asText()).isEqualTo("T-DEMO-001");
        assertThat(binding.path("tenants").get(0).path("lastUsed").asBoolean()).isTrue();
        assertThat(binding.path("tenants").get(1).path("tenantId").asText()).isEqualTo("T-DEMO-002");
        assertThat(binding.path("tenants").get(1).path("elderUserId").asLong()).isEqualTo(106L);
        assertThat(binding.path("tenants").get(1).path("elderName").asText()).isEqualTo("梁秀兰");
    }

    @Test
    void elderSwitchTenantIsolatesIdentityHealthAndFamilyCalls() throws Exception {
        JsonNode first = elderLogin(null, "13800000001");
        String t1 = first.path("accessToken").asText();
        assertThat(first.path("tenantId").asText()).isEqualTo("T-DEMO-001");
        assertThat(first.path("elderUserId").asLong()).isEqualTo(1L);
        assertThat(first.path("boundTenants")).hasSize(2);

        mockMvc.perform(get("/api/health/elder/1/latest-blood-pressure")
                        .header("Authorization", "Bearer " + t1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.systolic").value(138))
                .andExpect(jsonPath("$.data.diastolic").value(86));
        mockMvc.perform(get("/api/family/contacts").param("elderUserId", "999")
                        .header("Authorization", "Bearer " + t1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.elderUserId").value(1))
                .andExpect(jsonPath("$.data.items.length()").value(3));

        JsonNode second = switchTenant(t1, "T-DEMO-002", first.path("refreshToken").asText());
        String t2 = second.path("accessToken").asText();
        assertThat(second.path("tenantId").asText()).isEqualTo("T-DEMO-002");
        assertThat(second.path("switchedFrom").asText()).isEqualTo("T-DEMO-001");
        assertThat(second.path("elderUserId").asLong()).isEqualTo(106L);
        assertThat(second.path("elderName").asText()).isEqualTo("梁秀兰");
        assertThat(second.path("familyName").asText()).isEqualTo("梁志远");
        JsonNode jwt2 = claims(t2);
        assertThat(jwt2.path("tid").asText()).isEqualTo("T-DEMO-002");
        assertThat(jwt2.path("role").asText()).isEqualTo("ELDER");
        assertThat(jwt2.path("euid").asLong()).isEqualTo(106L);

        // 切换后 /me、健康、语音与亲情通话全部落在 T-DEMO-002 的梁秀兰档案
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + t2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.elderUserId").value(106))
                .andExpect(jsonPath("$.data.familyName").value("梁志远"))
                .andExpect(jsonPath("$.data.boundTenants.length()").value(2));
        mockMvc.perform(get("/api/health/elder/999/latest-blood-pressure")
                        .header("Authorization", "Bearer " + t2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.elderUserId").value(106))
                .andExpect(jsonPath("$.data.systolic").value(122))
                .andExpect(jsonPath("$.data.diastolic").value(76));
        mockMvc.perform(post("/api/voice/query")
                        .header("Authorization", "Bearer " + t2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"帮我查一下上次量的血压\",\"elderUserId\":999}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.answer").value(org.hamcrest.Matchers.containsString("122 比 76")));
        mockMvc.perform(get("/api/family/contacts").param("elderUserId", "999")
                        .header("Authorization", "Bearer " + t2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.elderUserId").value(106))
                .andExpect(jsonPath("$.data.items.length()").value(2));
        mockMvc.perform(get("/api/family/calls").param("elderUserId", "999")
                        .header("Authorization", "Bearer " + t2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.elderUserId").value(106))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].familyName").value("梁志远"));

        // 租户头与 JWT 不一致一律 403
        mockMvc.perform(get("/api/health/records").param("elderUserId", "999")
                        .header("Authorization", "Bearer " + t2)
                        .header("X-Tenant-Id", "T-DEMO-001"))
                .andExpect(status().isForbidden());

        // 切回原机构后恢复 138/86，默认上次机构随切换记住 T-DEMO-001
        JsonNode back = switchTenant(t2, "T-DEMO-001", second.path("refreshToken").asText());
        String t3 = back.path("accessToken").asText();
        assertThat(back.path("elderUserId").asLong()).isEqualTo(1L);
        mockMvc.perform(get("/api/health/elder/999/latest-blood-pressure")
                        .header("Authorization", "Bearer " + t3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.systolic").value(138))
                .andExpect(jsonPath("$.data.diastolic").value(86));
        JsonNode binding = mapper.readTree(mockMvc.perform(get("/api/public/phone-binding")
                        .param("phone", "13800000001")
                        .header("X-Phone-Verify-Token", phoneVerifyToken("13800000001")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        assertThat(binding.path("tenantId").asText()).isEqualTo("T-DEMO-001");
    }

    @Test
    void elderSwitchRejectsUnboundDisabledAndUnauthenticated() throws Exception {
        JsonNode login = elderLogin(null, "13800000001");
        String t1 = login.path("accessToken").asText();
        mockMvc.perform(post("/api/auth/elder-switch-tenant")
                        .header("Authorization", "Bearer " + t1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"T-DEMO-003\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/auth/elder-switch-tenant")
                        .header("Authorization", "Bearer " + t1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"T-DEMO-DISABLED\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/auth/elder-switch-tenant")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"T-DEMO-002\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void familyCanOrderAcrossBoundOrganisationsAndTasksStayIsolated() throws Exception {
        String t1 = mapper.readTree(mockMvc.perform(post("/api/auth/demo-login"))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("data").path("accessToken").asText();
        String t2 = mapper.readTree(mockMvc.perform(post("/api/auth/phone-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"T-DEMO-002\",\"phone\":\"13800000002\",\"code\":\""
                                + smsCode("T-DEMO-002", "13800000002") + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("data").path("accessToken").asText();

        // 家属经 T-DEMO-001 会话为梁秀兰向 T-DEMO-002 下单
        JsonNode created = mapper.readTree(mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + t1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"familyUserId\":107,\"elderUserId\":106,\"tenantId\":\"T-DEMO-002\","
                                + "\"serviceType\":\"康复按摩\",\"timeSlot\":\"2026-12-31 16:00-17:00\","
                                + "\"address\":\"松和院区 1 号楼 101\",\"remark\":\"跨机构下单\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.tenantId").value("T-DEMO-002"))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString()).path("data");
        long orderId = created.path("id").asLong();

        // 订单按机构隔离：T-DEMO-002 可见，T-DEMO-001 列表不可见且按 ID 查询 404
        assertThat(ids("/api/orders", t2)).contains(orderId);
        assertThat(ids("/api/orders", t1)).doesNotContain(orderId);
        mockMvc.perform(get("/api/orders/" + orderId).header("Authorization", "Bearer " + t1))
                .andExpect(status().isNotFound());

        // 未绑定机构下单 403；跨机构错配家属 403；未认证 401
        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + t1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"familyUserId\":102,\"elderUserId\":101,\"tenantId\":\"T-DEMO-003\","
                                + "\"serviceType\":\"康复按摩\",\"timeSlot\":\"2026-12-31 16:00-17:00\","
                                + "\"address\":\"邻悦片区\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + t1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"familyUserId\":2,\"elderUserId\":106,\"tenantId\":\"T-DEMO-002\","
                                + "\"serviceType\":\"康复按摩\",\"timeSlot\":\"2026-12-31 16:00-17:00\","
                                + "\"address\":\"松和院区 1 号楼 101\"}"))
                .andExpect(status().isForbidden());

        // 护工只见本机构任务：T-DEMO-002 护工 109 不见 T-DEMO-001 任务 1/2，T-DEMO-001 护工 3 不见 201
        Set<Long> twoTasks = ids("/api/care-tasks?caregiverUserId=109", t2);
        assertThat(twoTasks).contains(201L).doesNotContain(1L, 2L);
        Set<Long> oneTasks = ids("/api/care-tasks?caregiverUserId=3", t1);
        assertThat(oneTasks).contains(1L, 2L).doesNotContain(201L);
        mockMvc.perform(post("/api/care-tasks/201/accept").param("caregiverUserId", "3")
                        .header("Authorization", "Bearer " + t1))
                .andExpect(status().isNotFound());
    }
}
