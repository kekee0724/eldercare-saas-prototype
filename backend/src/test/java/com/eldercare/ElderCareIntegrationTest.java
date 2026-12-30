package com.eldercare;

import com.eldercare.mapper.CareTaskMapper;
import com.eldercare.mapper.UserMapper;
import com.eldercare.service.HealthService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 真 MySQL + 真 Redis 联调测试（通过环境变量 MYSQL_PORT / REDIS_PORT 指定本地实例）。
 * 测试事务自动回滚，测试数据使用独立 elderId / requestKey，不污染演示 seed。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ElderCareIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired StringRedisTemplate redisTemplate;
    @Autowired HealthService healthService;
    @Autowired CareTaskMapper careTaskMapper;
    @Autowired UserMapper userMapper;

    private final Long isolatedElderId = 990001L;
    private String tempRequestKey;

    @AfterEach
    void cleanRedis() {
        redisTemplate.delete(healthService.latestCacheKey(isolatedElderId, "BLOOD_PRESSURE"));
        if (tempRequestKey != null) {
            redisTemplate.delete("eldercare:appointment:lock:" + tempRequestKey);
            tempRequestKey = null;
        }
    }

    @Test
    void systemPingShowsMysqlAndRedisUp() throws Exception {
        String body = mockMvc.perform(get("/api/system/ping"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();
        JsonNode info = objectMapper.readTree(body).path("data");
        assertThat(info.path("mysql").asText()).startsWith("UP:");
        assertThat(info.path("redis").asText()).startsWith("UP:");
    }

    @Test
    void userCrudWorks() throws Exception {
        String create = mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"测试老人甲","role":"ELDER","contactCode":"DEMO-TEST-01","address":"演示地址"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("ELDER"))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(create).path("data").path("id").asLong();

        mockMvc.perform(get("/api/users/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("测试老人甲"));

        mockMvc.perform(put("/api/users/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"测试老人乙","role":"ELDER","contactCode":"DEMO-TEST-01"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("测试老人乙"));

        mockMvc.perform(delete("/api/users/{id}", id)).andExpect(status().isOk());
        mockMvc.perform(get("/api/users/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void orderStatusTransitionFollowsStateMachine() throws Exception {
        String created = mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"familyUserId":2,"elderUserId":1,"serviceType":"康复按摩","timeSlot":"2026-12-31 09:00-10:00","address":"演示小区 1 号楼 101"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(created).path("data").path("id").asLong();

        mockMvc.perform(post("/api/orders/{id}/status", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\",\"caregiverUserId\":3}"))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/orders/{id}/status", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACCEPTED\",\"caregiverUserId\":3}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("ACCEPTED"));
        mockMvc.perform(post("/api/orders/{id}/status", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_SERVICE\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("IN_SERVICE"));
        mockMvc.perform(post("/api/orders/{id}/status", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("COMPLETED"));
    }

    @Test
    void healthReportAndLatestBloodPressureCacheWork() throws Exception {
        mockMvc.perform(get("/api/health/elder/{id}/latest-blood-pressure", isolatedElderId))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/health/records")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"elderUserId":990001,"recordType":"BLOOD_PRESSURE","systolic":140,"diastolic":90,"measuredAt":"2026-12-30 09:00:00","source":"TEST"}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.systolic").value(140));

        String key = healthService.latestCacheKey(isolatedElderId, "BLOOD_PRESSURE");
        assertThat(redisTemplate.opsForValue().get(key)).contains("\"systolic\":140");

        mockMvc.perform(post("/api/health/records")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"elderUserId":990001,"recordType":"BLOOD_PRESSURE","systolic":130,"diastolic":85,"measuredAt":"2026-12-29 09:00:00","source":"TEST"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/health/elder/{id}/latest-blood-pressure", isolatedElderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.systolic").value(140))
                .andExpect(jsonPath("$.data.diastolic").value(90));
    }

    @Test
    void appointmentDuplicateSubmissionBlockedByRedis() throws Exception {
        tempRequestKey = "test-" + UUID.randomUUID();
        String payload = """
                {"requestKey":"%s","elderUserId":1,"familyUserId":2,"serviceType":"助浴护理",
                 "serviceDate":"2026-12-31","timeSlot":"09:00-10:00","address":"演示小区 1 号楼 101"}
                """.formatted(tempRequestKey);

        String created = mockMvc.perform(post("/api/appointments")
                        .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("BOOKED"))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(created).path("data").path("id").asLong();
        assertThat(redisTemplate.hasKey("eldercare:appointment:lock:" + tempRequestKey)).isTrue();

        mockMvc.perform(post("/api/appointments")
                        .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("重复预约")));

        mockMvc.perform(delete("/api/appointments/{id}", id)).andExpect(status().isOk());
        assertThat(redisTemplate.hasKey("eldercare:appointment:lock:" + tempRequestKey)).isFalse();
    }

    @Test
    void careTaskAcceptAndSubmitRecordWork() throws Exception {
        mockMvc.perform(post("/api/care-tasks/2/accept").param("caregiverUserId", "3"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("ACCEPTED"));

        mockMvc.perform(post("/api/care-tasks/2/record").param("caregiverUserId", "3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"serviceNote":"完成上门测血压并叮嘱按时服药","systolic":135,"diastolic":85,"heartRate":74,"glucoseValue":5.6}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.systolic").value(135));

        assertThat(careTaskMapper.findById(2L).getServiceNote()).contains("上门测血压");
        assertThat(healthService.latestBloodPressure(4L).getSystolic()).isEqualTo(135);
        redisTemplate.delete(healthService.latestCacheKey(4L, "BLOOD_PRESSURE"));
    }

    @Test
    void voiceQueryReturnsLatestBloodPressureAndBroadcastText() throws Exception {
        mockMvc.perform(post("/api/voice/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"text":"帮我查一下上次量的血压","elderUserId":1,"mode":"rule"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.intent").value("LATEST_BLOOD_PRESSURE"))
                .andExpect(jsonPath("$.data.answer").value(org.hamcrest.Matchers.containsString("138 比 86")))
                .andExpect(jsonPath("$.data.engine").value("rule-keywords-prototype"));
    }

    @Test
    void deepseekModeIsHonestWhenEnvKeyAbsent() throws Exception {
        if (System.getenv("DEEPSEEK_API_KEY") != null) {
            return; // 有环境变量时由 curl 真联调验证，此处仅验证未配置时的诚实降级
        }
        mockMvc.perform(post("/api/voice/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"text":"帮我查一下上次量的血压","elderUserId":1,"mode":"deepseek"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.engine").value("deepseek-intent-unavailable"));
    }

    @Test
    void iotHeartbeatMqttReadingAlertAndVoiceLoop() throws Exception {
        String deviceId = "BP-TEST-" + UUID.randomUUID().toString().substring(0, 8);
        String heartbeatKey = "eldercare:iot:heartbeat:" + deviceId;
        try {
            mockMvc.perform(post("/api/iot/heartbeat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"deviceId":"%s","elderUserId":1,"deviceType":"BLOOD_PRESSURE_MONITOR","model":"DEMO-BP-100"}
                                    """.formatted(deviceId)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.online").value(true))
                    .andExpect(jsonPath("$.data.deviceId").value(deviceId));

            assertThat(redisTemplate.hasKey(heartbeatKey)).isTrue();

            mockMvc.perform(get("/api/iot/devices"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[?(@.deviceId == '" + deviceId + "')].online").value(org.hamcrest.Matchers.hasItem(true)));

            mockMvc.perform(post("/api/iot/readings")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"deviceId":"%s","elderUserId":1,"systolic":152,"diastolic":96,"heartRate":88,"protocol":"MQTT"}
                                    """.formatted(deviceId)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.record.systolic").value(152))
                    .andExpect(jsonPath("$.data.alert.alertType").value("BLOOD_PRESSURE_HIGH"))
                    .andExpect(jsonPath("$.data.alert.familyUserIds[0]").value(2));

            mockMvc.perform(get("/api/notifications?familyUserId=2"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[0].title").value(org.hamcrest.Matchers.containsString("血压偏高")));

            mockMvc.perform(post("/api/voice/query")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"text":"帮我查一下上次量的血压","elderUserId":1,"mode":"rule"}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.answer").value(org.hamcrest.Matchers.containsString("152 比 96")));
        } finally {
            redisTemplate.delete(heartbeatKey);
            redisTemplate.delete(healthService.latestCacheKey(1L, "BLOOD_PRESSURE"));
        }
    }

    @Test
    void mybatisPlusBaseMapperAndXmlComplexSqlCoexist() {
        // BaseMapper 通用查询（MyBatis-Plus）
        assertThat(userMapper.selectById(1L).getName()).isEqualTo("演示老人甲");
        assertThat(userMapper.selectById(1L).getTenantId()).isEqualTo("T-DEMO-001");
        // 手写 XML 复杂 SQL（动态 WHERE + 子查询）
        assertThat(userMapper.list("ELDER", null)).hasSize(2);
        assertThat(userMapper.findFamilyByElder(1L)).extracting("id").containsExactly(2L);
    }

    @Test
    void tenantLineFilterIsolatesRowsByHeader() throws Exception {
        mockMvc.perform(get("/api/system/tenant"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tenantId").value("T-DEMO-001"))
                .andExpect(jsonPath("$.data.visibleUserCount").value(5));

        mockMvc.perform(get("/api/system/tenant").header("X-Tenant-Id", "T-OTHER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tenantId").value("T-OTHER"))
                .andExpect(jsonPath("$.data.visibleUserCount").value(0));

        mockMvc.perform(get("/api/users").header("X-Tenant-Id", "T-OTHER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());

        // BaseMapper selectById 同样被租户行级过滤
        mockMvc.perform(get("/api/users/1").header("X-Tenant-Id", "T-OTHER"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));

        // 非法租户头回退默认租户，避免注入
        mockMvc.perform(get("/api/system/tenant").header("X-Tenant-Id", "T-1' OR '1'='1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tenantId").value("T-DEMO-001"));
    }
}
