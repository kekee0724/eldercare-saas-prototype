package com.eldercare.service;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * DeepSeek 真调客户端：由 Spring AI 1.1.2 ChatClient 经 OpenAI 兼容协议对接 DeepSeek。
 * - 密钥只从进程环境变量 DEEPSEEK_API_KEY 读取，不读取配置文件字面量、仓库或系统凭证存储；
 * - 负责「意图理解」与「基于数据库事实的回答组织」；
 * - 所有健康数值与测量时间先由 MyBatis 查询 MySQL 真实记录形成事实，再交给模型组织语言；
 * - 回答组织后做数字守卫：模型输出中出现的任何数字必须来自数据库事实，否则拒绝并降级规则模板；
 * - 诊断信息只含模型名、耗时、状态，绝不包含密钥、请求头或响应体原文。
 */
@Component
public class DeepSeekIntentClient {
    private static final String ENV_KEY = "DEEPSEEK_API_KEY";
    private static final String MODEL = "deepseek-chat";
    private static final Pattern NUMBER = Pattern.compile("\\d+(?:\\.\\d+)?");
    private static final Set<String> ALLOWED_INTENTS = Set.of(
            "HEALTH_SUMMARY", "LATEST_BLOOD_PRESSURE", "LATEST_HEART_RATE", "LATEST_BLOOD_GLUCOSE",
            "LATEST_BLOOD_OXYGEN", "LATEST_BODY_TEMPERATURE",
            "APPOINTMENT_QUERY", "ORDER_QUERY", "HELP", "UNKNOWN");
    private static final String INTENT_SYSTEM_PROMPT =
            "你是语音意图分类器，只输出一个意图枚举值，禁止输出数值、解释或其他文字。" +
            "可选值：HEALTH_SUMMARY, LATEST_BLOOD_PRESSURE, LATEST_HEART_RATE, LATEST_BLOOD_GLUCOSE, " +
            "LATEST_BLOOD_OXYGEN, LATEST_BODY_TEMPERATURE, APPOINTMENT_QUERY, ORDER_QUERY, HELP, UNKNOWN。" +
            "判定规则：健康摘要/健康汇总/总结一下健康/健康状况/身体情况→HEALTH_SUMMARY；" +
            "血压/高压/低压→LATEST_BLOOD_PRESSURE；心率/心跳→LATEST_HEART_RATE；" +
            "血糖→LATEST_BLOOD_GLUCOSE；血氧/氧饱和度→LATEST_BLOOD_OXYGEN；" +
            "体温/发烧→LATEST_BODY_TEMPERATURE；预约→APPOINTMENT_QUERY；订单/服务→ORDER_QUERY；" +
            "帮助/你好/能做什么→HELP；其余→UNKNOWN。";
    private static final String ANSWER_SYSTEM_PROMPT =
            "你是适老助老语音助手的回答组织器。只能依据用户提供的【数据库事实】组织一段温暖、简明、口语化的中文回答，" +
            "长度控制在 1 至 2 句、不超过 90 个汉字。严禁编造、改写、推算任何数值、日期或结论；" +
            "严禁输出【数据库事实】中未出现的阿拉伯数字；严禁给出医疗诊断或用药建议；" +
            "严禁输出免责声明、标题或标签；事实写明暂无记录时如实说暂未查到。";

    private final ObjectProvider<ChatClient> chatClientProvider;
    private final boolean envKeyPresent;

    public DeepSeekIntentClient(ObjectProvider<ChatClient> chatClientProvider) {
        this.chatClientProvider = chatClientProvider;
        String key = System.getenv(ENV_KEY);
        this.envKeyPresent = key != null && !key.isBlank();
    }

    /** 仅报告环境变量与 Spring AI 客户端是否就绪，绝不返回或打印密钥值。 */
    public boolean enabled() {
        return envKeyPresent && chatClientProvider.getIfAvailable() != null;
    }

    /** 意图理解：返回允许的意图枚举及脱敏调用诊断；未配置、超时、鉴权失败或越界时 ok=false。 */
    public DeepSeekResult classify(String text) {
        if (!enabled() || text == null || text.isBlank()) {
            return DeepSeekResult.failure("disabled");
        }
        return call(INTENT_SYSTEM_PROMPT, text, "intent");
    }

    /**
     * 回答组织：仅把数据库事实交给模型润色，不把数值生成权交给模型。
     * 若输出数字不被数据库事实覆盖，或包含诊断/免责声明，则拒绝并返回失败，由调用方降级规则模板。
     */
    public DeepSeekResult compose(String userText, String intent, String facts) {
        if (!enabled() || intent == null || facts == null || facts.isBlank()) {
            return DeepSeekResult.failure("disabled");
        }
        String prompt = "用户问题：" + (userText == null ? "" : userText.trim())
                + "\n意图：" + intent
                + "\n【数据库事实】" + facts.trim();
        DeepSeekResult result = call(ANSWER_SYSTEM_PROMPT, prompt, "answer");
        if (!result.ok()) {
            return result;
        }
        String answer = result.value();
        if (answer.isBlank() || answer.length() > 200) {
            return DeepSeekResult.failure("length_guard_rejected", result.model(), result.elapsedMs());
        }
        if (!numbersGrounded(answer, facts)) {
            return DeepSeekResult.failure("numeric_guard_rejected", result.model(), result.elapsedMs());
        }
        if (answer.contains("诊断") || answer.contains("免责") || answer.contains("AI 生成说明")) {
            return DeepSeekResult.failure("policy_guard_rejected", result.model(), result.elapsedMs());
        }
        return result;
    }

    /**
     * AI 健康报告：只接收服务端算好的统计量文本，不接收原始记录/姓名/联系方式。
     * 输出数字必须全部来自统计量，否则拒绝，调用方降级模板。
     */
    public DeepSeekResult report(String statisticsText) {
        if (!enabled() || statisticsText == null || statisticsText.isBlank()) {
            return DeepSeekResult.failure("disabled");
        }
        String system = "你是健康报告撰写助手。只能依据用户提供的【统计量】写一段给家属看的中文小结，"
                + "不超过 300 字。严禁出现统计量中未出现的阿拉伯数字，严禁医疗诊断、用药建议与风险定级，"
                + "只描述记录次数、平均与最近值等统计事实。";
        DeepSeekResult result = call(system, "【统计量】" + statisticsText.trim(), "report");
        if (!result.ok()) return result;
        String text = result.value();
        if (text.isBlank() || text.length() > 600) {
            return DeepSeekResult.failure("length_guard_rejected", result.model(), result.elapsedMs());
        }
        if (!numbersGrounded(text, statisticsText)) {
            return DeepSeekResult.failure("numeric_guard_rejected", result.model(), result.elapsedMs());
        }
        if (text.contains("诊断") || text.contains("用药") || text.contains("处方")) {
            return DeepSeekResult.failure("policy_guard_rejected", result.model(), result.elapsedMs());
        }
        return result;
    }

    /** 数字守卫：回答中出现的每个数字都必须已经存在于数据库事实中。 */
    static boolean numbersGrounded(String answer, String facts) {
        Set<String> grounded = new HashSet<>();
        Matcher factMatcher = NUMBER.matcher(facts == null ? "" : facts);
        while (factMatcher.find()) {
            grounded.add(normalizeNumber(factMatcher.group()));
        }
        Matcher answerMatcher = NUMBER.matcher(answer == null ? "" : answer);
        while (answerMatcher.find()) {
            if (!grounded.contains(normalizeNumber(answerMatcher.group()))) {
                return false;
            }
        }
        return true;
    }

    /** 归一化前导零，避免「08:30」与「8:30」被误判为编造数值。 */
    private static String normalizeNumber(String raw) {
        int dot = raw.indexOf('.');
        String intPart = dot >= 0 ? raw.substring(0, dot) : raw;
        String fracPart = dot >= 0 ? raw.substring(dot) : "";
        int i = 0;
        while (i < intPart.length() - 1 && intPart.charAt(i) == '0') {
            i++;
        }
        return intPart.substring(i) + fracPart;
    }

    private DeepSeekResult call(String system, String user, String stage) {
        long start = System.nanoTime();
        try {
            ChatClient client = chatClientProvider.getIfAvailable();
            if (client == null) {
                return DeepSeekResult.failure("client_unavailable");
            }
            ChatResponse response = client.prompt()
                    .system(system)
                    .user(user)
                    .call()
                    .chatResponse();
            String content = response == null || response.getResult() == null
                    || response.getResult().getOutput() == null
                    ? null : response.getResult().getOutput().getText();
            long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
            ChatResponseMetadata metadata = response == null ? null : response.getMetadata();
            String model = metadata != null && metadata.getModel() != null ? metadata.getModel() : MODEL;
            if (content == null || content.isBlank()) {
                return DeepSeekResult.failure("empty_response", model, elapsedMs);
            }
            String value = content.trim();
            if ("intent".equals(stage)) {
                String intent = value.toUpperCase(Locale.ROOT);
                if (!ALLOWED_INTENTS.contains(intent)) {
                    return DeepSeekResult.failure("intent_out_of_range", model, elapsedMs);
                }
                return DeepSeekResult.success(intent, model, elapsedMs);
            }
            return DeepSeekResult.success(value, model, elapsedMs);
        } catch (Exception ex) {
            // 不记录异常响应体或请求头，避免任何敏感信息外泄
            long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
            return DeepSeekResult.failure("call_failed", MODEL, elapsedMs);
        }
    }

    /** 脱敏调用结果：只含文本、模型名、耗时与状态，不含密钥或原始 HTTP 信息。 */
    public record DeepSeekResult(boolean ok, String value, String model, long elapsedMs, String status) {
        public static DeepSeekResult success(String value, String model, long elapsedMs) {
            return new DeepSeekResult(true, value, model, elapsedMs, "ok");
        }

        public static DeepSeekResult failure(String status) {
            return new DeepSeekResult(false, null, MODEL, 0L, status);
        }

        public static DeepSeekResult failure(String status, String model, long elapsedMs) {
            return new DeepSeekResult(false, null, model == null ? MODEL : model, elapsedMs, status);
        }

        public Map<String, Object> toMeta(String stage) {
            Map<String, Object> meta = new LinkedHashMap<>();
            meta.put("provider", "DeepSeek");
            meta.put("model", model);
            meta.put("stage", stage);
            meta.put("status", status);
            meta.put("elapsedMs", elapsedMs);
            return meta;
        }
    }
}
