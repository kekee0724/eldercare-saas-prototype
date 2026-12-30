package com.eldercare.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Set;

/**
 * 可选 DeepSeek 意图分类器：仅读取进程环境变量 DEEPSEEK_API_KEY，不读取任何配置文件、仓库或系统凭证存储。
 * 仅做「意图枚举分类」，不生成健康数值与播报文本；所有业务数据仍由 MyBatis 查询真实 MySQL 记录生成。
 * 环境变量未设置或调用失败时返回 null，由 VoiceIntentService 降级到规则关键词引擎。
 */
@Component
public class DeepSeekIntentClient {
    private static final String ENV_KEY = "DEEPSEEK_API_KEY";
    private static final String API_URL = "https://api.deepseek.com/v1/chat/completions";
    private static final String MODEL = "deepseek-chat";
    private static final Set<String> ALLOWED_INTENTS = Set.of(
            "LATEST_BLOOD_PRESSURE", "LATEST_HEART_RATE", "LATEST_BLOOD_GLUCOSE",
            "APPOINTMENT_QUERY", "ORDER_QUERY", "HELP", "UNKNOWN");
    private static final String SYSTEM_PROMPT =
            "你是语音意图分类器，只输出一个意图枚举值，禁止输出数值、解释或其他文字。" +
            "可选值：LATEST_BLOOD_PRESSURE, LATEST_HEART_RATE, LATEST_BLOOD_GLUCOSE, " +
            "APPOINTMENT_QUERY, ORDER_QUERY, HELP, UNKNOWN。" +
            "判定规则：血压/高压/低压→LATEST_BLOOD_PRESSURE；心率/心跳→LATEST_HEART_RATE；" +
            "血糖→LATEST_BLOOD_GLUCOSE；预约→APPOINTMENT_QUERY；订单/服务→ORDER_QUERY；" +
            "帮助/你好/能做什么→HELP；其余→UNKNOWN。";

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String apiKey;

    public DeepSeekIntentClient(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.apiKey = System.getenv(ENV_KEY);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    /** 仅报告环境变量是否配置，绝不返回或打印 key 值。 */
    public boolean enabled() {
        return apiKey != null && !apiKey.isBlank();
    }

    /** 返回允许的意图枚举；未配置、超时、鉴权失败或输出越界时返回 null。 */
    public String classify(String text) {
        if (!enabled() || text == null || text.isBlank()) {
            return null;
        }
        try {
            String body = objectMapper.writeValueAsString(new java.util.LinkedHashMap<String, Object>() {{
                put("model", MODEL);
                put("temperature", 0);
                put("max_tokens", 16);
                put("stream", false);
                put("messages", java.util.List.of(
                        java.util.Map.of("role", "system", "content", SYSTEM_PROMPT),
                        java.util.Map.of("role", "user", "content", text)));
            }});
            HttpRequest request = HttpRequest.newBuilder(URI.create(API_URL))
                    .timeout(Duration.ofSeconds(8))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                return null;
            }
            JsonNode root = objectMapper.readTree(response.body());
            JsonNode content = root.path("choices").path(0).path("message").path("content");
            if (content.isMissingNode() || !content.isTextual()) {
                return null;
            }
            String intent = content.asText().trim().toUpperCase(java.util.Locale.ROOT);
            return ALLOWED_INTENTS.contains(intent) ? intent : null;
        } catch (Exception ex) {
            // 不记录响应体或请求头，避免任何敏感信息外泄
            return null;
        }
    }
}
