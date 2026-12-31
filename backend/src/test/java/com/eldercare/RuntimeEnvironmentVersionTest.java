package com.eldercare;

import com.eldercare.service.RuntimeEnvironmentService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 运行环境判定：网页不弹 App 更新，仅原生 App 与 uni-app 打包 App 才做版本更新判定。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RuntimeEnvironmentVersionTest {
    private static final String PROOF = "eldercare-native-shell-proof-20261231";
    private static final String[] APPS = {"anban", "health", "service", "admin"};

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper mapper;

    private JsonNode data(MockHttpServletRequestBuilder request) throws Exception {
        return mapper.readTree(mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString()).path("data");
    }

    private MockHttpServletRequestBuilder appGet(String path, String bridge) {
        return get(path)
                .header(RuntimeEnvironmentService.HEADER_ENV, "APP")
                .header(RuntimeEnvironmentService.HEADER_PLATFORM, "android")
                .header(RuntimeEnvironmentService.HEADER_BRIDGE, bridge)
                .header(RuntimeEnvironmentService.HEADER_PROOF, PROOF);
    }

    @Test
    void webPagesNeverPromptUpdateEvenWithSpoofedUa() throws Exception {
        for (String appKey : APPS) {
            String path = "/api/app-versions/" + appKey + "/latest?currentVersion=0.0.1&currentVersionCode=1";
            JsonNode web = data(get(path));
            assertThat(web.path("runtimeEnv").asText()).isEqualTo("WEB");
            assertThat(web.path("updateEligible").asBoolean()).isFalse();
            assertThat(web.path("updatePromptAllowed").asBoolean()).isFalse();
            assertThat(web.path("hasUpdate").asBoolean()).isFalse();
            assertThat(web.path("forceUpdate").asBoolean()).isFalse();
            // 下载页仍可展示版本公告元数据
            assertThat(web.path("latestVersion").asText()).matches("\\d+\\.\\d+\\.\\d+");
            assertThat(web.path("sha256").asText()).hasSize(64);
            assertThat(web.path("downloadUrl").asText()).startsWith("/download/");
            assertThat(web.path("history").isArray()).isTrue();

            // 伪装原生 UA 也不弹
            JsonNode spoofed = data(get(path).header("User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) ElderCareUniApp/1.0.0 ElderCareAndroidNative"));
            assertThat(spoofed.path("runtimeEnv").asText()).isEqualTo("WEB");
            assertThat(spoofed.path("hasUpdate").asBoolean()).isFalse();
            assertThat(spoofed.path("forceUpdate").asBoolean()).isFalse();

            // 仅声明 APP 环境头，缺平台/桥接/凭证 → WEB
            JsonNode partial = data(get(path).header(RuntimeEnvironmentService.HEADER_ENV, "APP"));
            assertThat(partial.path("updateEligible").asBoolean()).isFalse();
            assertThat(partial.path("hasUpdate").asBoolean()).isFalse();

            // 凭证不匹配 → WEB
            JsonNode badProof = data(get(path)
                    .header(RuntimeEnvironmentService.HEADER_ENV, "APP")
                    .header(RuntimeEnvironmentService.HEADER_PLATFORM, "android")
                    .header(RuntimeEnvironmentService.HEADER_BRIDGE, RuntimeEnvironmentService.BRIDGE_ANDROID_NATIVE)
                    .header(RuntimeEnvironmentService.HEADER_PROOF, "invalid-proof"));
            assertThat(badProof.path("runtimeEnv").asText()).isEqualTo("WEB");
            assertThat(badProof.path("hasUpdate").asBoolean()).isFalse();
        }
    }

    @Test
    void appRuntimePromptsOnlyOnLowerVersionAndForceThreshold() throws Exception {
        for (String appKey : APPS) {
            String base = "/api/app-versions/" + appKey + "/latest";
            JsonNode latest = data(appGet(base, RuntimeEnvironmentService.BRIDGE_ANDROID_NATIVE));
            int latestCode = latest.path("versionCode").asInt();
            int minCode = latest.path("minSupportedVersionCode").asInt();

            JsonNode equal = data(appGet(base + "?currentVersionCode=" + latestCode,
                    RuntimeEnvironmentService.BRIDGE_ANDROID_NATIVE));
            assertThat(equal.path("runtimeEnv").asText()).isEqualTo("APP");
            assertThat(equal.path("updateEligible").asBoolean()).isTrue();
            assertThat(equal.path("hasUpdate").asBoolean()).isFalse();
            assertThat(equal.path("forceUpdate").asBoolean()).isFalse();

            int lower = Math.max(minCode, latestCode - 1);
            JsonNode lowerRes = data(appGet(base + "?currentVersionCode=" + lower,
                    RuntimeEnvironmentService.BRIDGE_ANDROID_NATIVE));
            assertThat(lowerRes.path("hasUpdate").asBoolean()).isEqualTo(lower < latestCode);
            assertThat(lowerRes.path("forceUpdate").asBoolean()).isFalse();

            if (minCode > 1) {
                JsonNode belowMin = data(appGet(base + "?currentVersionCode=" + (minCode - 1),
                        RuntimeEnvironmentService.BRIDGE_ANDROID_NATIVE));
                assertThat(belowMin.path("hasUpdate").asBoolean()).isTrue();
                assertThat(belowMin.path("forceUpdate").asBoolean()).isTrue();
            }

            JsonNode higher = data(appGet(base + "?currentVersionCode=" + (latestCode + 10),
                    RuntimeEnvironmentService.BRIDGE_ANDROID_NATIVE));
            assertThat(higher.path("hasUpdate").asBoolean()).isFalse();
            assertThat(higher.path("forceUpdate").asBoolean()).isFalse();
        }
    }

    @Test
    void uniAppShellBridgeIsRecognisedAsAppRuntime() throws Exception {
        String base = "/api/app-versions/service/latest";
        JsonNode latest = data(appGet(base, RuntimeEnvironmentService.BRIDGE_UNIAPP_SHELL));
        int latestCode = latest.path("versionCode").asInt();
        assertThat(latest.path("runtimeEnv").asText()).isEqualTo("APP");
        assertThat(latest.path("updateEligible").asBoolean()).isTrue();

        JsonNode equal = data(appGet(base + "?currentVersionCode=" + latestCode,
                RuntimeEnvironmentService.BRIDGE_UNIAPP_SHELL));
        assertThat(equal.path("hasUpdate").asBoolean()).isFalse();

        JsonNode lower = data(appGet(base + "?currentVersionCode=1",
                RuntimeEnvironmentService.BRIDGE_UNIAPP_SHELL));
        assertThat(lower.path("hasUpdate").asBoolean()).isTrue();
    }
}
