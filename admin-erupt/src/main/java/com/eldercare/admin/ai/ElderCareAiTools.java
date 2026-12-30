package com.eldercare.admin.ai;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import xyz.erupt.annotation.ai.AiToolbox;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;

/**
 * 补充验收②：erupt-ai Agent 工具注册（@AiToolbox + langchain4j @Tool）。
 * 注册 QUERY_LATEST_BP 工具，查询指定老人最近一次血压；数值一律来自业务后端真实 MySQL/MyBatis-Plus 记录，
 * 不让模型生成健康数值或诊断结论。仅部署在独立管理后台模块，保持业务后端零 JPA。
 */
@AiToolbox
@Component
public class ElderCareAiTools {

    private final String backendBaseUrl;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();
    private volatile String cachedAccessToken = "";
    private volatile Instant tokenExpiresAt = Instant.EPOCH;

    public ElderCareAiTools(@Value("${app.eldercare-backend:http://127.0.0.1:8081}") String backendBaseUrl) {
        this.backendBaseUrl = backendBaseUrl;
    }

    /** 演示租户自动登录获取 JWT，令牌仅驻留内存、不落日志；后端强鉴权后工具链路保持可用。 */
    private String accessToken() throws Exception {
        if (!cachedAccessToken.isEmpty() && Instant.now().isBefore(tokenExpiresAt)) return cachedAccessToken;
        HttpRequest login = HttpRequest.newBuilder(URI.create(backendBaseUrl + "/api/auth/demo-login"))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{}"))
                .build();
        HttpResponse<String> resp = httpClient.send(login, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() != 200) throw new IllegalStateException("demo-login failed: " + resp.statusCode());
        int start = resp.body().indexOf("\"accessToken\":\"");
        if (start < 0) throw new IllegalStateException("accessToken missing");
        start += "\"accessToken\":\"".length();
        int end = resp.body().indexOf('"', start);
        cachedAccessToken = resp.body().substring(start, end);
        tokenExpiresAt = Instant.now().plusSeconds(600);
        return cachedAccessToken;
    }

    @Tool("QUERY_LATEST_BP：查询指定老人最近一次血压记录（返回收缩压/舒张压/测量时间，仅演示数据，非医疗诊断）")
    public String QUERY_LATEST_BP(@P("老人用户ID，演示 seed 为 1 或 4") Long elderUserId) {
        long elderId = elderUserId == null ? 1L : elderUserId;
        try {
            HttpRequest request = HttpRequest.newBuilder(
                            URI.create(backendBaseUrl + "/api/health/elder/" + elderId + "/latest-blood-pressure"))
                    .timeout(Duration.ofSeconds(5))
                    .header("Authorization", "Bearer " + accessToken())
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 401) {
                cachedAccessToken = "";
                request = HttpRequest.newBuilder(
                                URI.create(backendBaseUrl + "/api/health/elder/" + elderId + "/latest-blood-pressure"))
                        .timeout(Duration.ofSeconds(5))
                        .header("Authorization", "Bearer " + accessToken())
                        .GET()
                        .build();
                response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            }
            return response.statusCode() == 200
                    ? response.body()
                    : "{\"error\":\"backend_http_" + response.statusCode() + "\"}";
        } catch (Exception ex) {
            return "{\"error\":\"backend_unavailable\",\"message\":\"" + ex.getClass().getSimpleName() + "\"}";
        }
    }
}
