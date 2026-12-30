package com.eldercare.service;

import com.eldercare.entity.Appointment;
import com.eldercare.entity.HealthRecord;
import com.eldercare.entity.ServiceOrder;
import com.eldercare.service.DeepSeekIntentClient.DeepSeekResult;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 语音意图查询：
 * - DeepSeek 真调负责「意图理解」与「基于数据库事实的回答组织」；
 * - 所有健康数值与测量时间先由 MyBatis 查询 MySQL 真实记录形成事实，再交给模型组织语言，
 *   并经数字守卫校验，模型不得编造或改写数值；
 * - DeepSeek 未配置、超时或鉴权失败时自动降级离线规则引擎，回答仍由真实记录生成；
 * - 每条回答均附「AI 生成说明」，诊断信息只含模型名、耗时与状态。
 */
@Service
public class VoiceIntentService {
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm");
    private static final String ENGINE = "rule-keywords-prototype";
    private static final String ENGINE_DEEPSEEK = "deepseek-intent-and-answer";
    private static final String ENGINE_DEEPSEEK_UNAVAILABLE = "deepseek-intent-unavailable";
    private static final String DISCLAIMER =
            "AI 生成说明：基于规则与关键词解析，数值来自数据库真实演示记录，非医疗诊断依据";
    private static final String DISCLAIMER_DEEPSEEK =
            "AI 生成说明：DeepSeek 负责意图理解与回答组织，数值来自数据库真实演示记录，非医疗诊断依据";

    private final HealthService healthService;
    private final AppointmentService appointmentService;
    private final OrderService orderService;
    private final DeepSeekIntentClient deepSeekIntentClient;

    public VoiceIntentService(HealthService healthService,
                              AppointmentService appointmentService,
                              OrderService orderService,
                              DeepSeekIntentClient deepSeekIntentClient) {
        this.healthService = healthService;
        this.appointmentService = appointmentService;
        this.orderService = orderService;
        this.deepSeekIntentClient = deepSeekIntentClient;
    }

    public VoiceQueryResponse query(String text, Long elderUserId) {
        return query(text, elderUserId, "auto");
    }

    public VoiceQueryResponse query(String text, Long elderUserId, String mode) {
        String q = text == null ? "" : text.trim();
        Long elderId = elderUserId == null ? 1L : elderUserId;
        String m = mode == null || mode.isBlank() ? "auto" : mode.trim().toLowerCase(java.util.Locale.ROOT);

        if ("rule".equals(m)) {
            return finalize(buildByIntent(ruleDetect(q), elderId), q, null, true);
        }
        DeepSeekResult intentResult = deepSeekIntentClient.classify(q);
        if ("deepseek".equals(m)) {
            if (!intentResult.ok()) {
                Map<String, Object> meta = new LinkedHashMap<>();
                meta.put("provider", "rule-fallback");
                meta.put("status", "deepseek_unavailable");
                meta.put("fallback", true);
                meta.put("intent", intentResult.toMeta("intent"));
                return new VoiceQueryResponse("UNKNOWN",
                        "DeepSeek 意图理解不可用（未配置 DEEPSEEK_API_KEY 或调用失败），请使用默认规则模式。",
                        null, ENGINE_DEEPSEEK_UNAVAILABLE, DISCLAIMER, meta);
            }
            return finalize(buildByIntent(intentResult.value(), elderId), q, intentResult, false);
        }
        // auto：先由 DeepSeek 理解意图，查库形成事实后由 DeepSeek 组织回答；任一环节失败自动降级规则引擎
        String intent = intentResult.ok() ? intentResult.value() : ruleDetect(q);
        return finalize(buildByIntent(intent, elderId), q, intentResult.ok() ? intentResult : null, false);
    }

    private String ruleDetect(String q) {
        if (q.contains("健康摘要") || q.contains("健康汇总") || q.contains("总结一下健康")
                || q.contains("健康状况") || q.contains("身体情况")) return "HEALTH_SUMMARY";
        if (q.contains("血压") || q.contains("高压") || q.contains("低压")) return "LATEST_BLOOD_PRESSURE";
        if (q.contains("心率") || q.contains("心跳")) return "LATEST_HEART_RATE";
        if (q.contains("血糖")) return "LATEST_BLOOD_GLUCOSE";
        if (q.contains("血氧") || q.contains("氧饱和度")) return "LATEST_BLOOD_OXYGEN";
        if (q.contains("体温") || q.contains("发烧")) return "LATEST_BODY_TEMPERATURE";
        if (q.contains("预约")) return "APPOINTMENT_QUERY";
        if (q.contains("订单") || q.contains("服务")) return "ORDER_QUERY";
        if (q.contains("帮助") || q.contains("能做什么") || q.contains("你好")) return "HELP";
        return "UNKNOWN";
    }

    private VoiceQueryResponse finalize(TemplateResult tr, String userText,
                                        DeepSeekResult intentResult, boolean forcedRule) {
        String answer = tr.answer();
        String engine = ENGINE;
        String disclaimer = DISCLAIMER;
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("provider", "rule");
        meta.put("status", "rule_only");
        meta.put("fallback", false);
        if (intentResult != null) {
            meta.put("intent", intentResult.toMeta("intent"));
        }
        if (intentResult != null && !"UNKNOWN".equals(tr.intent())) {
            DeepSeekResult answerResult = deepSeekIntentClient.compose(userText, tr.intent(), tr.facts());
            meta.put("answer", answerResult.toMeta("answer"));
            if (answerResult.ok()) {
                answer = answerResult.value();
                engine = ENGINE_DEEPSEEK;
                disclaimer = DISCLAIMER_DEEPSEEK;
                meta.put("provider", "DeepSeek");
                meta.put("status", "ok");
                meta.put("fallback", false);
            } else {
                meta.put("provider", "rule-fallback");
                meta.put("status", "deepseek_answer_failed");
                meta.put("fallback", true);
            }
        } else if (!forcedRule) {
            meta.put("status", intentResult == null ? "deepseek_unavailable" : "rule_unknown_intent");
            meta.put("fallback", intentResult == null);
        }
        return new VoiceQueryResponse(tr.intent(), answer, tr.data(), engine, disclaimer, meta);
    }

    private TemplateResult buildByIntent(String intent, Long elderId) {
        switch (intent) {
            case "HEALTH_SUMMARY": {
                HealthRecord bp = healthService.latestBloodPressure(elderId);
                HealthRecord hr = healthService.getLatest(elderId, "HEART_RATE");
                HealthRecord gl = healthService.getLatest(elderId, "BLOOD_GLUCOSE");
                HealthRecord ox = healthService.getLatest(elderId, "BLOOD_OXYGEN");
                HealthRecord tp = healthService.getLatest(elderId, "BODY_TEMPERATURE");
                StringBuilder sb = new StringBuilder("AI 健康摘要：");
                sb.append(bp == null ? "暂无最近血压记录；"
                        : String.format("最近一次血压 %d 比 %d 毫米汞柱（%s）；",
                                bp.getSystolic(), bp.getDiastolic(), bp.getMeasuredAt().format(TIME_FMT)));
                sb.append(hr == null ? "暂无心率记录；"
                        : String.format("最近一次心率每分钟 %d 次（%s）；",
                                hr.getHeartRate(), hr.getMeasuredAt().format(TIME_FMT)));
                sb.append(gl == null ? "暂无血糖记录；"
                        : String.format("最近一次血糖 %s 毫摩尔每升（%s，%s）；",
                                gl.getGlucoseValue(), glucoseLabel(gl.getGlucoseContext()), gl.getMeasuredAt().format(TIME_FMT)));
                sb.append(ox == null ? "暂无血氧记录；"
                        : String.format("最近一次血氧 %d%%（%s）；",
                                ox.getSpo2(), ox.getMeasuredAt().format(TIME_FMT)));
                sb.append(tp == null ? "暂无体温记录。"
                        : String.format("最近一次体温 %s 摄氏度（%s）。",
                                tp.getTemperature(), tp.getMeasuredAt().format(TIME_FMT)));
                Map<String, Object> data = new LinkedHashMap<>();
                data.put("bloodPressure", bp == null ? null
                        : Map.of("systolic", bp.getSystolic(), "diastolic", bp.getDiastolic(),
                                "measuredAt", bp.getMeasuredAt().format(TIME_FMT)));
                data.put("heartRate", hr == null ? null
                        : Map.of("heartRate", hr.getHeartRate(), "measuredAt", hr.getMeasuredAt().format(TIME_FMT)));
                data.put("bloodGlucose", gl == null ? null
                        : Map.of("glucoseValue", gl.getGlucoseValue(), "glucoseContext", glucoseLabel(gl.getGlucoseContext()),
                                "measuredAt", gl.getMeasuredAt().format(TIME_FMT)));
                data.put("bloodOxygen", ox == null ? null
                        : Map.of("spo2", ox.getSpo2(), "measuredAt", ox.getMeasuredAt().format(TIME_FMT)));
                data.put("bodyTemperature", tp == null ? null
                        : Map.of("temperature", tp.getTemperature(), "measuredAt", tp.getMeasuredAt().format(TIME_FMT)));
                String facts = sb.substring("AI 健康摘要：".length());
                return new TemplateResult(intent, sb.toString(), facts, data);
            }
            case "LATEST_BLOOD_PRESSURE": {
                HealthRecord bp = healthService.latestBloodPressure(elderId);
                if (bp == null) {
                    return new TemplateResult(intent,
                            "暂未查到最近一次血压记录，请先上报测量值。",
                            "数据库事实：暂无最近血压记录。", null);
                }
                String answer = String.format("最近一次血压为 %d 比 %d 毫米汞柱，测量时间 %s。",
                        bp.getSystolic(), bp.getDiastolic(), bp.getMeasuredAt().format(TIME_FMT));
                return new TemplateResult(intent, answer, "数据库事实：" + answer, bp);
            }
            case "LATEST_HEART_RATE": {
                HealthRecord hr = healthService.getLatest(elderId, "HEART_RATE");
                if (hr == null) {
                    return new TemplateResult(intent, "暂未查到心率记录。", "数据库事实：暂无心率记录。", null);
                }
                String answer = String.format("最近一次心率为每分钟 %d 次，测量时间 %s。",
                        hr.getHeartRate(), hr.getMeasuredAt().format(TIME_FMT));
                return new TemplateResult(intent, answer, "数据库事实：" + answer, hr);
            }
            case "LATEST_BLOOD_GLUCOSE": {
                HealthRecord gl = healthService.getLatest(elderId, "BLOOD_GLUCOSE");
                if (gl == null) {
                    return new TemplateResult(intent, "暂未查到血糖记录。", "数据库事实：暂无血糖记录。", null);
                }
                String answer = String.format("最近一次%s血糖为 %s 毫摩尔每升，测量时间 %s。",
                        glucoseLabel(gl.getGlucoseContext()), gl.getGlucoseValue(),
                        gl.getMeasuredAt().format(TIME_FMT));
                return new TemplateResult(intent, answer, "数据库事实：" + answer, gl);
            }
            case "LATEST_BLOOD_OXYGEN": {
                HealthRecord ox = healthService.getLatest(elderId, "BLOOD_OXYGEN");
                if (ox == null) {
                    return new TemplateResult(intent, "暂未查到血氧记录。", "数据库事实：暂无血氧记录。", null);
                }
                String answer = String.format("最近一次血氧为 %d%%，测量时间 %s。",
                        ox.getSpo2(), ox.getMeasuredAt().format(TIME_FMT));
                return new TemplateResult(intent, answer, "数据库事实：" + answer, ox);
            }
            case "LATEST_BODY_TEMPERATURE": {
                HealthRecord tp = healthService.getLatest(elderId, "BODY_TEMPERATURE");
                if (tp == null) {
                    return new TemplateResult(intent, "暂未查到体温记录。", "数据库事实：暂无体温记录。", null);
                }
                String answer = String.format("最近一次体温为 %s 摄氏度，测量时间 %s。",
                        tp.getTemperature(), tp.getMeasuredAt().format(TIME_FMT));
                return new TemplateResult(intent, answer, "数据库事实：" + answer, tp);
            }
            case "APPOINTMENT_QUERY": {
                List<Appointment> list = appointmentService.list(elderId);
                if (list.isEmpty()) {
                    return new TemplateResult(intent, "当前没有预约记录。", "数据库事实：当前没有预约记录。", list);
                }
                Appointment first = list.get(0);
                String answer = String.format("最近一条预约是 %s，%s %s，状态 %s。",
                        first.getServiceType(), first.getServiceDate(), first.getTimeSlot(), first.getStatus());
                return new TemplateResult(intent, answer, "数据库事实：" + answer, list);
            }
            case "ORDER_QUERY": {
                List<ServiceOrder> list = orderService.list(null, elderId);
                if (list.isEmpty()) {
                    return new TemplateResult(intent, "当前没有服务订单。", "数据库事实：当前没有服务订单。", list);
                }
                ServiceOrder first = list.get(0);
                String answer = String.format("最新服务订单为 %s，状态 %s。", first.getServiceType(), first.getStatus());
                return new TemplateResult(intent, answer, "数据库事实：" + answer, list);
            }
            case "HELP": {
                String answer = "我是 AI 语音助手，可以帮您查询最近一次血压、心率、血糖、血氧、体温、预约和服务订单，也可以说「健康摘要」汇总最近记录。例如说：帮我查一下上次量的血压。";
                return new TemplateResult(intent, answer, answer, null);
            }
            default:
                return new TemplateResult("UNKNOWN",
                        "没有识别到该问题。您可以说：帮我查一下上次量的血压，或说「健康摘要」。",
                        "", null);
        }
    }

    private static String glucoseLabel(String context) {
        return "POSTPRANDIAL".equals(context) ? "餐后" : "空腹";
    }

    private record TemplateResult(String intent, String answer, String facts, Object data) {}

    public record VoiceQueryResponse(String intent, String answer, Object data,
                                     String engine, String disclaimer, Map<String, Object> aiMeta) {}
}
