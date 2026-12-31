package com.eldercare;

import com.eldercare.mapper.CareTaskMapper;
import com.eldercare.mapper.UserMapper;
import com.eldercare.service.HealthService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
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
@ActiveProfiles("test")
@Transactional
class ElderCareIntegrationTest {

    private static final String ADMIN_TOKEN = "test-only-admin-token-not-used-in-production";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired StringRedisTemplate redisTemplate;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired HealthService healthService;
    @Autowired CareTaskMapper careTaskMapper;
    @Autowired UserMapper userMapper;

    private final Long isolatedElderId = 990001L;
    private String tempRequestKey;
    private String accessToken;

    @BeforeEach
    void authenticate() throws Exception {
        String body = mockMvc.perform(post("/api/auth/demo-login"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        accessToken = objectMapper.readTree(body).path("data").path("accessToken").asText();
        assertThat(accessToken).isNotBlank();
    }

    private ResultActions req(MockHttpServletRequestBuilder builder) throws Exception {
        return mockMvc.perform(builder.header("Authorization", "Bearer " + accessToken));
    }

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
        String body = req(get("/api/system/ping"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();
        JsonNode info = objectMapper.readTree(body).path("data");
        assertThat(info.path("mysql").asText()).isEqualTo("UP");
        assertThat(info.path("redis").asText()).isEqualTo("UP");
        assertThat(info.path("mysqlVersion").asText()).isNotBlank();
        assertThat(info.path("redisPong").asText()).isEqualTo("PONG");
        assertThat(info.path("components").path("database").path("status").asText()).isEqualTo("UP");
        assertThat(info.path("components").path("cache").path("status").asText()).isEqualTo("UP");
    }

    @Test
    void userCrudWorks() throws Exception {
        String create = req(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"测试老人甲","role":"ELDER","contactCode":"DEMO-TEST-01","address":"演示地址"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("ELDER"))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(create).path("data").path("id").asLong();

        req(get("/api/users/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("测试老人甲"));

        req(put("/api/users/{id}", id)
                        .header("X-Demo-Admin-Token", ADMIN_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"测试老人乙","role":"ELDER","contactCode":"DEMO-TEST-01"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("测试老人乙"));

        req(delete("/api/users/{id}", id).header("X-Demo-Admin-Token", ADMIN_TOKEN))
                .andExpect(status().isOk());
        req(get("/api/users/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void orderStatusTransitionFollowsStateMachine() throws Exception {
        String created = req(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"familyUserId":2,"elderUserId":1,"serviceType":"康复按摩","timeSlot":"2026-12-31 09:00-10:00","address":"演示小区 1 号楼 101"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(created).path("data").path("id").asLong();

        req(post("/api/orders/{id}/status", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\",\"caregiverUserId\":3}"))
                .andExpect(status().isConflict());

        req(post("/api/orders/{id}/status", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACCEPTED\",\"caregiverUserId\":3}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("ACCEPTED"));
        req(post("/api/orders/{id}/status", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_SERVICE\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("IN_SERVICE"));
        req(post("/api/orders/{id}/status", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("COMPLETED"));
    }

    @Test
    void healthReportAndLatestBloodPressureCacheWork() throws Exception {
        req(get("/api/health/elder/{id}/latest-blood-pressure", isolatedElderId))
                .andExpect(status().isNotFound());

        req(post("/api/health/records")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"elderUserId":990001,"recordType":"BLOOD_PRESSURE","systolic":140,"diastolic":90,"measuredAt":"2026-12-30 09:00:00","source":"TEST"}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.systolic").value(140));

        String key = healthService.latestCacheKey(isolatedElderId, "BLOOD_PRESSURE");
        assertThat(redisTemplate.opsForValue().get(key)).contains("\"systolic\":140");

        req(post("/api/health/records")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"elderUserId":990001,"recordType":"BLOOD_PRESSURE","systolic":130,"diastolic":85,"measuredAt":"2026-12-29 09:00:00","source":"TEST"}
                                """))
                .andExpect(status().isOk());

        req(get("/api/health/elder/{id}/latest-blood-pressure", isolatedElderId))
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

        String created = req(post("/api/appointments")
                        .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("BOOKED"))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(created).path("data").path("id").asLong();
        assertThat(redisTemplate.hasKey("eldercare:appointment:lock:" + tempRequestKey)).isTrue();

        req(post("/api/appointments")
                        .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("重复预约")));

        req(delete("/api/appointments/{id}", id)).andExpect(status().isOk());
        assertThat(redisTemplate.hasKey("eldercare:appointment:lock:" + tempRequestKey)).isFalse();
    }

    @Test
    void careTaskAcceptAndSubmitRecordWork() throws Exception {
        // 测试事务内重置任务状态，避免与真实演示库中已执行的接单/记录数据耦合
        jdbc.update("UPDATE care_task SET status='ASSIGNED', service_note='待接单', systolic=NULL, "
                + "diastolic=NULL, heart_rate=NULL, glucose_value=NULL, completed_at=NULL WHERE id=2");
        req(post("/api/care-tasks/2/accept").param("caregiverUserId", "3"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("ACCEPTED"));

        req(post("/api/care-tasks/2/record").param("caregiverUserId", "3")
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
    void careTaskRecordWithCompletedOrderDoesNotThrowRollbackException() throws Exception {
        // 当关联订单已处于 COMPLETED 时，服务记录提交不得因非法流转异常污染事务导致 500
        jdbc.update("UPDATE service_order SET status = 'COMPLETED' WHERE id = 1");
        jdbc.update("UPDATE care_task SET status='ACCEPTED', service_note='待提交服务记录', "
                + "systolic=NULL, diastolic=NULL, heart_rate=NULL, glucose_value=NULL, completed_at=NULL WHERE id=1");
        req(post("/api/care-tasks/1/record").param("caregiverUserId", "3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"serviceNote":"已完成订单的服务记录补录","systolic":158,"diastolic":98,"heartRate":86}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));
        redisTemplate.delete(healthService.latestCacheKey(1L, "BLOOD_PRESSURE"));
    }

    @Test
    void voiceQueryReturnsLatestBloodPressureAndBroadcastText() throws Exception {
        // 从真实数据源读取当前最新血压，避免与演示租户运行时数据（如 IoT 上报）耦合
        String latest = req(get("/api/health/elder/1/latest-blood-pressure"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode bp = objectMapper.readTree(latest).path("data");
        String expected = bp.path("systolic").asText() + " 比 " + bp.path("diastolic").asText();
        req(post("/api/voice/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"text":"帮我查一下上次量的血压","elderUserId":1,"mode":"rule"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.intent").value("LATEST_BLOOD_PRESSURE"))
                .andExpect(jsonPath("$.data.answer").value(org.hamcrest.Matchers.containsString(expected)))
                .andExpect(jsonPath("$.data.engine").value("rule-keywords-prototype"))
                .andExpect(jsonPath("$.data.disclaimer").value(org.hamcrest.Matchers.containsString("AI 生成说明")));
    }

    @Test
    void voiceQueryReturnsHealthSummaryFromRealRecords() throws Exception {
        String latest = req(get("/api/health/elder/1/latest-blood-pressure"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode bp = objectMapper.readTree(latest).path("data");
        String expected = bp.path("systolic").asText() + " 比 " + bp.path("diastolic").asText();
        req(post("/api/voice/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"text":"帮我生成健康摘要","elderUserId":1,"mode":"rule"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.intent").value("HEALTH_SUMMARY"))
                .andExpect(jsonPath("$.data.answer").value(org.hamcrest.Matchers.containsString(expected)))
                .andExpect(jsonPath("$.data.answer").value(org.hamcrest.Matchers.containsString("AI 健康摘要")))
                .andExpect(jsonPath("$.data.disclaimer").value(org.hamcrest.Matchers.containsString("AI 生成说明")));
    }

    @Test
    void deepseekModeIsHonestWhenEnvKeyAbsent() throws Exception {
        if (System.getenv("DEEPSEEK_API_KEY") != null) {
            return; // 有环境变量时由 curl 真联调验证，此处仅验证未配置时的诚实降级
        }
        req(post("/api/voice/query")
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
            req(post("/api/iot/heartbeat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"deviceId":"%s","elderUserId":1,"deviceType":"BLOOD_PRESSURE_MONITOR","model":"DEMO-BP-100"}
                                    """.formatted(deviceId)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.online").value(true))
                    .andExpect(jsonPath("$.data.deviceId").value(deviceId));

            assertThat(redisTemplate.hasKey(heartbeatKey)).isTrue();

            req(get("/api/iot/devices"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[?(@.deviceId == '" + deviceId + "')].online").value(org.hamcrest.Matchers.hasItem(true)));

            req(post("/api/iot/readings")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"deviceId":"%s","elderUserId":1,"systolic":152,"diastolic":96,"heartRate":88,"protocol":"MQTT"}
                                    """.formatted(deviceId)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.record.systolic").value(152))
                    .andExpect(jsonPath("$.data.alert.alertType").value("BLOOD_PRESSURE_HIGH"))
                    .andExpect(jsonPath("$.data.alert.familyUserIds[0]").value(2));

            req(get("/api/notifications?familyUserId=2"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[0].title").value(org.hamcrest.Matchers.containsString("血压偏高")));

            req(post("/api/voice/query")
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
        assertThat(userMapper.selectById(1L).getName()).isEqualTo("梁秀兰");
        assertThat(userMapper.selectById(1L).getTenantId()).isEqualTo("T-DEMO-001");
        // 手写 XML 复杂 SQL（动态 WHERE + 子查询）；演示库扩充老人档案时不硬编码总行数
        assertThat(userMapper.list("ELDER", null)).extracting("id").contains(1L);
        assertThat(userMapper.list("ELDER", null)).allSatisfy(u -> {
            assertThat(u.getRole()).isEqualTo("ELDER");
            assertThat(u.getTenantId()).isEqualTo("T-DEMO-001");
        });
        assertThat(userMapper.findFamilyByElder(1L)).extracting("id").contains(2L);
    }

    @Test
    void tenantLineFilterBindsTenantToJwtAndRejectsHeaderOverride() throws Exception {
        // 演示库档案数随 P0 更名扩充，改与真实 /api/users 返回数一致，不硬编码历史行数
        int visibleUsers = objectMapper.readTree(
                req(get("/api/users")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()
        ).path("data").size();
        req(get("/api/system/tenant"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tenantId").value("T-DEMO-001"))
                .andExpect(jsonPath("$.data.visibleUserCount").value(visibleUsers));

        // 生产级：客户端 X-Tenant-Id 不得覆盖 JWT 租户
        req(get("/api/system/tenant").header("X-Tenant-Id", "T-OTHER"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        req(get("/api/system/tenant").header("X-Tenant-Id", "T-1' OR '1'='1"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void voiceAsrUploadIsHonestWhenNoAsrServiceConfigured() throws Exception {
        // 未接入外部 ASR 时：不伪造识别文本，明确告知服务端语音转写未接入并引导打字输入
        req(multipart("/api/voice/asr")
                .file(new org.springframework.mock.web.MockMultipartFile(
                        "audio", "demo.m4a", "audio/mp4", new byte[]{0x00, 0x01, 0x02})))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.asrAvailable").value(false))
                .andExpect(jsonPath("$.data.transcript").doesNotExist())
                .andExpect(jsonPath("$.data.message").value("服务端语音转写未接入，可打字输入"));
    }

    @Test
    void voiceAsrRejectsEmptyAudioAndRequiresAuth() throws Exception {
        req(multipart("/api/voice/asr")
                .file(new org.springframework.mock.web.MockMultipartFile(
                        "audio", "empty.m4a", "audio/mp4", new byte[0])))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        mockMvc.perform(multipart("/api/voice/asr")
                        .file(new org.springframework.mock.web.MockMultipartFile(
                                "audio", "demo.m4a", "audio/mp4", new byte[]{0x01})))
                .andExpect(status().isUnauthorized());
    }
}
