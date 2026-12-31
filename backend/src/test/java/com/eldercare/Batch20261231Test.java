package com.eldercare;

import com.eldercare.service.AppVersionService;
import com.eldercare.service.RuntimeEnvironmentService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 2026-12-31 整批：手机号预绑定、多指标上报与版本公告单测。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class Batch20261231Test {
    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper mapper;
    @Autowired AppVersionService appVersionService;
    @Autowired org.springframework.data.redis.core.StringRedisTemplate redis;

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder appGet(String path) {
        return get(path)
                .header(RuntimeEnvironmentService.HEADER_ENV, "APP")
                .header(RuntimeEnvironmentService.HEADER_PLATFORM, "android")
                .header(RuntimeEnvironmentService.HEADER_BRIDGE, RuntimeEnvironmentService.BRIDGE_ANDROID_NATIVE)
                .header(RuntimeEnvironmentService.HEADER_PROOF, "eldercare-native-shell-proof-20261231");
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

    /** 统一登录顺序测试助手：先手机号发码+验证，再带凭证查询机构。 */
    private JsonNode verifiedBinding(String phone) throws Exception {
        redis.delete(com.eldercare.service.SmsCodeService.codeKey("PHONE", phone));
        redis.delete(com.eldercare.service.SmsCodeService.rateKey("PHONE", phone));
        String code = postJson("/api/auth/sms-code", "{\"phone\":\"" + phone + "\"}", null)
                .path("demoCode").asText();
        JsonNode verify = postJson("/api/auth/phone-verify",
                "{\"phone\":\"" + phone + "\",\"code\":\"" + code + "\"}", null);
        String verifyToken = verify.path("phoneVerifyToken").asText();
        String body = mockMvc.perform(get("/api/public/phone-binding").param("phone", phone)
                        .header("X-Phone-Verify-Token", verifyToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).path("data");
    }

    @Test
    void phoneBindingAutoFillsTenantAndUnboundPhoneIsFriendly() throws Exception {
        redis.delete(com.eldercare.service.SmsCodeService.codeKey("T-DEMO-001", "13800000001"));
        redis.delete(com.eldercare.service.SmsCodeService.rateKey("T-DEMO-001", "13800000001"));
        JsonNode bound = verifiedBinding("13800000001");
        assertThat(bound.path("bound").asBoolean()).isTrue();
        assertThat(bound.path("tenantId").asText()).isEqualTo("T-DEMO-001");
        assertThat(bound.path("tenantName").asText()).isEqualTo("榕安邻里照护站");
        assertThat(bound.path("elderName").asText()).isEqualTo("梁秀兰");

        JsonNode unbound = verifiedBinding("13999999999");
        assertThat(unbound.path("bound").asBoolean()).isFalse();
        assertThat(unbound.path("message").asText()).contains("还没有绑定长辈");

        // 不传 tenantId：发码与登录均由后台预绑定自动带入
        String code = postJson("/api/auth/sms-code",
                "{\"tenantId\":\"T-DEMO-001\",\"phone\":\"13800000001\"}", null)
                .path("demoCode").asText();
        JsonNode login = postJson("/api/auth/elder-login",
                "{\"phone\":\"13800000001\",\"code\":\"" + code + "\"}", null);
        assertThat(login.path("tenantId").asText()).isEqualTo("T-DEMO-001");
        assertThat(login.path("elderName").asText()).isEqualTo("梁秀兰");
        assertThat(login.path("familyName").asText()).isEqualTo("梁志远");
        assertThat(login.path("role").asText()).isEqualTo("ELDER");
        assertThat(login.path("refreshToken").asText()).isNotBlank();

        // 过期 access token 通过 refresh 轮换并继续读取真实数据
        JsonNode refreshed = postJson("/api/auth/refresh",
                "{\"refreshToken\":\"" + login.path("refreshToken").asText() + "\"}", null);
        assertThat(refreshed.path("accessToken").asText()).isNotBlank();
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + refreshed.path("accessToken").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.elderName").value("梁秀兰"));
        // 旧 refresh token 已作废
        mockMvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + login.path("refreshToken").asText() + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void multiMetricReportCacheVoiceAndAbnormalAlertStayConsistent() throws Exception {
        String token = demoToken();
        // 各项独立上报：血糖（空腹/餐后）、血氧、体温、心率
        JsonNode gl = postJson("/api/iot/readings", """
                {"deviceId":"HEALTH-DEMO-001","elderUserId":1,"recordType":"BLOOD_GLUCOSE",
                 "glucoseValue":6.3,"glucoseContext":"FASTING","protocol":"HTTP"}
                """, token);
        assertThat(gl.path("record").path("glucoseValue").asDouble()).isEqualTo(6.3);
        assertThat(gl.path("record").path("glucoseContext").asText()).isEqualTo("FASTING");

        JsonNode glPost = postJson("/api/iot/readings", """
                {"deviceId":"HEALTH-DEMO-001","elderUserId":1,"recordType":"BLOOD_GLUCOSE",
                 "glucoseValue":11.8,"glucoseContext":"POSTPRANDIAL","protocol":"HTTP"}
                """, token);
        assertThat(glPost.path("alert").path("alertType").asText()).isEqualTo("BLOOD_GLUCOSE_HIGH");
        assertThat(glPost.path("alert").path("familyUserIds").toString()).contains("2");

        JsonNode ox = postJson("/api/iot/readings", """
                {"deviceId":"HEALTH-DEMO-001","elderUserId":1,"recordType":"BLOOD_OXYGEN",
                 "spo2":91,"protocol":"HTTP"}
                """, token);
        assertThat(ox.path("record").path("spo2").asInt()).isEqualTo(91);
        assertThat(ox.path("alert").path("alertType").asText()).isEqualTo("BLOOD_OXYGEN_LOW");

        JsonNode tp = postJson("/api/iot/readings", """
                {"deviceId":"HEALTH-DEMO-001","elderUserId":1,"recordType":"BODY_TEMPERATURE",
                 "temperature":38.2,"protocol":"HTTP"}
                """, token);
        assertThat(tp.path("record").path("temperature").asDouble()).isEqualTo(38.2);
        assertThat(tp.path("alert").path("alertType").asText()).isEqualTo("BODY_TEMPERATURE_HIGH");

        JsonNode hr = postJson("/api/iot/readings", """
                {"deviceId":"HEALTH-DEMO-001","elderUserId":1,"recordType":"HEART_RATE",
                 "heartRate":78,"protocol":"HTTP"}
                """, token);
        assertThat(hr.path("record").path("heartRate").asInt()).isEqualTo(78);
        assertThat(hr.path("alert").isNull()).isTrue();

        // 最新缓存、历史记录、语音三处读到同一值
        for (String[] pair : new String[][]{
                {"BLOOD_GLUCOSE", "11.8", "血糖"},
                {"BLOOD_OXYGEN", "91", "血氧"},
                {"BODY_TEMPERATURE", "38.2", "体温"},
                {"HEART_RATE", "78", "心率"},
        }) {
            JsonNode latest = mapper.readTree(mockMvc.perform(get("/api/health/elder/1/latest")
                            .param("recordType", pair[0]).header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
            assertThat(latest.path("recordType").asText()).isEqualTo(pair[0]);
            JsonNode voice = postJson("/api/voice/query",
                    "{\"text\":\"帮我查一下上次量的" + pair[2] + "\",\"elderUserId\":1,\"mode\":\"rule\"}", token);
            assertThat(voice.path("answer").asText()).contains(pair[1]);
            assertThat(voice.path("disclaimer").asText()).contains("数值来自数据库真实演示记录");
        }
        // 历史记录包含新上报值
        JsonNode records = mapper.readTree(mockMvc.perform(get("/api/health/records")
                        .param("elderUserId", "1").param("limit", "30")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        assertThat(records.toString()).contains("BLOOD_OXYGEN").contains("BODY_TEMPERATURE");
        // 家属通知已落库（仅站内记录，非短信/推送）
        mockMvc.perform(get("/api/notifications").param("familyUserId", "2")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].alertType").exists());
        // 非法枚举与越界值拒绝
        mockMvc.perform(post("/api/iot/readings").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content("{\"deviceId\":\"X\",\"elderUserId\":1,\"recordType\":\"BLOOD_OXYGEN\",\"spo2\":120}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void versionComparisonAndPublicVersionEndpoints() throws Exception {
        assertThat(AppVersionService.compare("1.10.0", "1.9.0")).isPositive();
        assertThat(AppVersionService.compare("1.0.2", "1.0.2")).isZero();
        assertThat(AppVersionService.compare("2.0.3", "2.0.4")).isNegative();
        assertThatThrownBy(() -> AppVersionService.compare("1.0", "1.0.2"))
                .isInstanceOf(com.eldercare.common.BusinessException.class);

        for (String appKey : new String[]{"anban", "health", "service", "admin"}) {
            JsonNode latest = mapper.readTree(mockMvc.perform(appGet("/api/app-versions/" + appKey + "/latest")
                            .param("currentVersion", "0.0.1"))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
            assertThat(latest.path("hasUpdate").asBoolean()).isTrue();
            assertThat(latest.path("latestVersion").asText()).matches("\\d+\\.\\d+\\.\\d+");
            assertThat(latest.path("sha256").asText()).hasSize(64);
            assertThat(latest.path("fileSize").asLong()).isPositive();
            assertThat(latest.path("downloadUrl").asText()).startsWith("/download/");
            assertThat(latest.path("history").isArray()).isTrue();
            assertThat(latest.path("history").size()).isGreaterThanOrEqualTo(1);

            JsonNode equal = mapper.readTree(mockMvc.perform(appGet("/api/app-versions/" + appKey + "/latest")
                            .param("currentVersion", latest.path("latestVersion").asText()))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
            assertThat(equal.path("hasUpdate").asBoolean()).isFalse();

            JsonNode future = mapper.readTree(mockMvc.perform(appGet("/api/app-versions/" + appKey + "/latest")
                            .param("currentVersion", "99.0.0"))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
            assertThat(future.path("hasUpdate").asBoolean()).isFalse();
        }
        mockMvc.perform(appGet("/api/app-versions/anban-family/latest").param("currentVersion", "1.0.0"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.appKey").value("service"));
        mockMvc.perform(appGet("/api/app-versions/unknown-app/latest"))
                .andExpect(status().isNotFound());
        mockMvc.perform(appGet("/api/app-versions/anban/latest").param("currentVersion", "abc"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(appGet("/api/app-versions/service/history"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].appKey").value("service"));
    }

    @Test
    void versionCodeNumericComparisonAndForceUpdateThreshold() throws Exception {
        // 跨大版本/次版本数值比较：2.0.10 必须高于 2.0.9，不能按字符串字典序比较
        assertThat(AppVersionService.compare("2.0.10", "2.0.9")).isPositive();
        assertThat(AppVersionService.compare("2.0.9", "2.0.10")).isNegative();
        assertThat(AppVersionService.compare("2.0.10", "2.0.10")).isZero();

        for (String appKey : new String[]{"anban", "health", "service", "admin"}) {
            JsonNode latest = mapper.readTree(mockMvc.perform(appGet("/api/app-versions/" + appKey + "/latest"))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
            int latestCode = latest.path("versionCode").asInt();
            int minCode = latest.path("minSupportedVersionCode").asInt();
            String latestVersion = latest.path("latestVersion").asText();
            assertThat(minCode).isPositive().isLessThanOrEqualTo(latestCode);

            // 等于最新版（versionCode 与 versionName 两种传参）→ hasUpdate=false，不弹窗
            JsonNode equalCode = mapper.readTree(mockMvc.perform(appGet("/api/app-versions/" + appKey + "/latest")
                            .param("currentVersionCode", String.valueOf(latestCode)))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
            assertThat(equalCode.path("hasUpdate").asBoolean()).isFalse();
            assertThat(equalCode.path("forceUpdate").asBoolean()).isFalse();
            JsonNode equalName = mapper.readTree(mockMvc.perform(appGet("/api/app-versions/" + appKey + "/latest")
                            .param("currentVersion", latestVersion))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
            assertThat(equalName.path("hasUpdate").asBoolean()).isFalse();

            // 低于最新版但高于最低支持版 → 提示更新但不强制
            int lower = Math.max(minCode, latestCode - 1);
            JsonNode lowerCode = mapper.readTree(mockMvc.perform(appGet("/api/app-versions/" + appKey + "/latest")
                            .param("currentVersionCode", String.valueOf(lower)))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
            assertThat(lowerCode.path("hasUpdate").asBoolean()).isEqualTo(lower < latestCode);
            assertThat(lowerCode.path("forceUpdate").asBoolean()).isFalse();

            // 高于最新版（含跨大版本）→ hasUpdate=false
            JsonNode higherCode = mapper.readTree(mockMvc.perform(appGet("/api/app-versions/" + appKey + "/latest")
                            .param("currentVersionCode", String.valueOf(latestCode + 10)))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
            assertThat(higherCode.path("hasUpdate").asBoolean()).isFalse();
            assertThat(higherCode.path("forceUpdate").asBoolean()).isFalse();
            JsonNode higherName = mapper.readTree(mockMvc.perform(appGet("/api/app-versions/" + appKey + "/latest")
                            .param("currentVersion", "99.0.0"))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
            assertThat(higherName.path("hasUpdate").asBoolean()).isFalse();

            // 低于最低支持版 → 仅此时触发强制更新
            if (minCode > 1) {
                JsonNode belowMin = mapper.readTree(mockMvc.perform(appGet("/api/app-versions/" + appKey + "/latest")
                                .param("currentVersionCode", String.valueOf(minCode - 1)))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
                assertThat(belowMin.path("hasUpdate").asBoolean()).isTrue();
                assertThat(belowMin.path("forceUpdate").asBoolean()).isTrue();
            }
        }
        // 跨大版本 versionName 比较：按当前最新版本号动态构造更高补丁号（如 2.0.10 → 2.0.11 / 2.0.12），不得误报更新
        JsonNode anbanLatest = mapper.readTree(mockMvc.perform(appGet("/api/app-versions/anban/latest"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        String[] seg = anbanLatest.path("latestVersion").asText().split("\\.");
        int patch = Integer.parseInt(seg[seg.length - 1]);
        for (int delta : new int[]{1, 2}) {
            String v = seg[0] + "." + seg[1] + "." + (patch + delta);
            JsonNode r = mapper.readTree(mockMvc.perform(appGet("/api/app-versions/anban/latest")
                            .param("currentVersion", v))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
            assertThat(r.path("hasUpdate").asBoolean()).isFalse();
        }
        mockMvc.perform(appGet("/api/app-versions/anban/latest").param("currentVersionCode", "0"))
                .andExpect(status().isBadRequest());
    }
}
