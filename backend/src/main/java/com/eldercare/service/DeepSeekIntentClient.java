package com.eldercare.service;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;

/**
 * 可选 DeepSeek 意图分类器：由 Spring AI 1.1.2 ChatClient 经 OpenAI 兼容协议对接 DeepSeek。
 * 密钥只从进程环境变量 DEEPSEEK_API_KEY 读取（application.yml 中 api-key: ${DEEPSEEK_API_KEY:}），
 * 不读取任何配置文件字面量、仓库或系统凭证存储；无环境变量时 Spring AI 自动装配回退，走离线规则引擎。
 * 仅做「意图枚举分类」，不生成健康数值与播报文本；所有业务数据仍由 MyBatis-Plus/MyBatis 查询真实 MySQL 记录生成。
 */
@Component
public class DeepSeekIntentClient {
    private static final String ENV_KEY = "DEEPSEEK_API_KEY";
    private static final Set<String> ALLOWED_INTENTS = Set.of(
            "HEALTH_SUMMARY", "LATEST_BLOOD_PRESSURE", "LATEST_HEART_RATE", "LATEST_BLOOD_GLUCOSE",
            "APPOINTMENT_QUERY", "ORDER_QUERY", "HELP", "UNKNOWN");
    private static final String SYSTEM_PROMPT =
            "你是语音意图分类器，只输出一个意图枚举值，禁止输出数值、解释或其他文字。" +
            "可选值：HEALTH_SUMMARY, LATEST_BLOOD_PRESSURE, LATEST_HEART_RATE, LATEST_BLOOD_GLUCOSE, " +
            "APPOINTMENT_QUERY, ORDER_QUERY, HELP, UNKNOWN。" +
            "判定规则：健康摘要/健康汇总/总结一下健康/健康状况/身体情况→HEALTH_SUMMARY；" +
            "血压/高压/低压→LATEST_BLOOD_PRESSURE；心率/心跳→LATEST_HEART_RATE；" +
            "血糖→LATEST_BLOOD_GLUCOSE；预约→APPOINTMENT_QUERY；订单/服务→ORDER_QUERY；" +
            "帮助/你好/能做什么→HELP；其余→UNKNOWN。";

    private final ObjectProvider<ChatClient> chatClientProvider;
    private final boolean envKeyPresent;

    public DeepSeekIntentClient(ObjectProvider<ChatClient> chatClientProvider) {
        this.chatClientProvider = chatClientProvider;
        String key = System.getenv(ENV_KEY);
        this.envKeyPresent = key != null && !key.isBlank();
    }

    /** 仅报告环境变量与 Spring AI 客户端是否就绪，绝不返回或打印 key 值。 */
    public boolean enabled() {
        return envKeyPresent && chatClientProvider.getIfAvailable() != null;
    }

    /** 返回允许的意图枚举；未配置、超时、鉴权失败或输出越界时返回 null，由调用方降级规则引擎。 */
    public String classify(String text) {
        if (!enabled() || text == null || text.isBlank()) {
            return null;
        }
        try {
            ChatClient client = chatClientProvider.getIfAvailable();
            if (client == null) {
                return null;
            }
            String content = client.prompt()
                    .system(SYSTEM_PROMPT)
                    .user(text)
                    .call()
                    .content();
            if (content == null) {
                return null;
            }
            String intent = content.trim().toUpperCase(Locale.ROOT);
            return ALLOWED_INTENTS.contains(intent) ? intent : null;
        } catch (Exception ex) {
            // 不记录响应体或请求头，避免任何敏感信息外泄
            return null;
        }
    }
}
