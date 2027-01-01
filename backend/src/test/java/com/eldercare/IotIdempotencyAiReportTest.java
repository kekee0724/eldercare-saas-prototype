package com.eldercare;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** IoT 幂等/冲突工单 + AI 报告统计量/降级标注 + 健康检查 AI 组件。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class IotIdempotencyAiReportTest {
    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired org.springframework.data.redis.core.StringRedisTemplate redis;

    @AfterEach
    void clearLatestCache() {
        // 测试上报的偏高血压会刷新 Redis 最新值缓存，事务回滚不回滚 Redis，必须清理
        redis.delete("eldercare:health:latest:T-DEMO-001:BLOOD_PRESSURE:1");
        redis.delete("eldercare:iot:heartbeat:IDEM-DEV-1");
    }

    private JsonNode postJson(String path, String json, String token) throws Exception {
        var req = post(path).contentType(MediaType.APPLICATION_JSON).content(json);
        if (token != null) req.header("Authorization", "Bearer " + token);
        String body = mockMvc.perform(req).andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).path("data");
    }

    private String demoToken() throws Exception {
        return postJson("/api/auth/demo-login", "{}", null).path("accessToken").asText();
    }

    private long count(String sql, Object... args) {
        Long v = jdbc.queryForObject(sql, Long.class, args);
        return v == null ? 0 : v;
    }

    @Test
    void iotReplayHasNoSideEffectsAndConflictCreatesResolvableTicket() throws Exception {
        String token = demoToken();
        String requestId = "test-req-" + System.nanoTime();
        // 偏高血压会触发家属通知，便于断言重放不重复通知
        String payload = "{\"deviceId\":\"IDEM-DEV-1\",\"elderUserId\":1,\"recordType\":\"BLOOD_PRESSURE\","
                + "\"systolic\":150,\"diastolic\":95,\"heartRate\":72,"
                + "\"measuredAt\":\"2026-12-31 08:00:00\",\"protocol\":\"HTTP\",\"requestId\":\"" + requestId + "\"}";
        long recordsBefore = count("SELECT COUNT(*) FROM health_record WHERE elder_user_id=1 AND source LIKE 'IOT:%IDEM-DEV-1%'");
        long notifBefore = count("SELECT COUNT(*) FROM notification WHERE device_id='IDEM-DEV-1'");

        JsonNode first = postJson("/api/iot/readings", payload, token);
        assertThat(first.path("ingestStatus").asText()).isEqualTo("ACCEPTED");
        assertThat(first.path("idempotentReplay").asBoolean()).isFalse();
        assertThat(first.path("payloadDigest").asText()).hasSize(64);
        long firstRecordId = first.path("record").path("id").asLong();
        assertThat(count("SELECT COUNT(*) FROM health_record WHERE elder_user_id=1 AND source LIKE 'IOT:%IDEM-DEV-1%'"))
                .isEqualTo(recordsBefore + 1);
        long notifAfterFirst = count("SELECT COUNT(*) FROM notification WHERE device_id='IDEM-DEV-1'");
        assertThat(notifAfterFirst).isGreaterThan(notifBefore);

        // 同键同摘要重放：同一记录，无新健康记录/通知副作用
        JsonNode replay = postJson("/api/iot/readings", payload, token);
        assertThat(replay.path("idempotentReplay").asBoolean()).isTrue();
        assertThat(replay.path("record").path("id").asLong()).isEqualTo(firstRecordId);
        assertThat(count("SELECT COUNT(*) FROM health_record WHERE elder_user_id=1 AND source LIKE 'IOT:%IDEM-DEV-1%'"))
                .isEqualTo(recordsBefore + 1);
        assertThat(count("SELECT COUNT(*) FROM notification WHERE device_id='IDEM-DEV-1'"))
                .isEqualTo(notifAfterFirst);

        // 同键异摘要冲突：建工单、不落新记录
        String conflict = payload.replace("\"systolic\":150", "\"systolic\":151");
        JsonNode conflictResult = postJson("/api/iot/readings", conflict, token);
        assertThat(conflictResult.path("ingestStatus").asText()).isEqualTo("CONFLICT");
        long ticketId = conflictResult.path("exceptionTicketId").asLong();
        assertThat(ticketId).isPositive();
        assertThat(count("SELECT COUNT(*) FROM health_record WHERE elder_user_id=1 AND source LIKE 'IOT:%IDEM-DEV-1%'"))
                .isEqualTo(recordsBefore + 1);

        // 工单可查可处理，重复冲突不重复建单
        JsonNode again = postJson("/api/iot/readings", conflict, token);
        assertThat(again.path("exceptionTicketId").asLong()).isEqualTo(ticketId);
        String listBody = mockMvc.perform(get("/api/iot/exception-tickets").param("status", "OPEN")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(listBody).contains(requestId);
        JsonNode resolved = postJson("/api/iot/exception-tickets/" + ticketId + "/resolve",
                "{\"resolution\":\"已核对，以首次上报为准\"}", token);
        assertThat(resolved.path("status").asText()).isEqualTo("RESOLVED");
        assertThat(resolved.path("resolution").asText()).contains("首次上报");
    }

    @Test
    void aiReportUsesStatisticsOnlyWithSourceLabelAndHealthShowsAiComponents() throws Exception {
        String token = demoToken();
        String body = mockMvc.perform(get("/api/health/elder/1/ai-report").param("days", "30")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();
        JsonNode data = mapper.readTree(body).path("data");
        assertThat(data.path("statistics").path("totalRecords").asInt()).isPositive();
        assertThat(data.path("source").asText()).isIn("AI_DEEPSEEK", "TEMPLATE_FALLBACK");
        assertThat(data.path("sourceLabel").asText()).contains("来源").contains("非医疗诊断");
        assertThat(data.path("reportText").asText()).isNotBlank();
        // 报告数字必须能在统计量文本中找到（模板与 AI 同一守卫口径的外部断言）
        String stats = data.path("statistics").toString();
        var matcher = java.util.regex.Pattern.compile("\\d+(?:\\.\\d+)?")
                .matcher(data.path("reportText").asText());
        while (matcher.find()) {
            String n = matcher.group();
            assertThat(stats.contains(n) || data.path("days").asText().equals(n)
                    || data.path("sourceLabel").asText().contains(n))
                    .as("报告数字 %s 应来自统计量", n).isTrue();
        }

        String health = mockMvc.perform(get("/api/system/health"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode ai = mapper.readTree(health).path("data").path("ai");
        assertThat(ai.path("deepSeekIntent").path("fallback").asText()).isEqualTo("rule-engine");
        assertThat(ai.path("asr").path("fallback").asText()).isEqualTo("text-input");
        assertThat(ai.path("aiReport").path("fallback").asText()).isEqualTo("template");
    }
}
