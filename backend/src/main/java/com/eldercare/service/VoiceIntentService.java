package com.eldercare.service;

import com.eldercare.entity.Appointment;
import com.eldercare.entity.HealthRecord;
import com.eldercare.entity.ServiceOrder;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 语音意图查询：
 * - 默认规则 + 关键词匹配（engine=rule-keywords-prototype），不依赖大模型；
 * - 若进程环境变量 DEEPSEEK_API_KEY 存在，可用 DeepSeek 做「意图枚举分类」，
 *   但健康数值与播报文本一律来自本地 MyBatis 查询的 MySQL 真实记录，不让大模型编造数值。
 */
@Service
public class VoiceIntentService {
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm");
    private static final String ENGINE = "rule-keywords-prototype";
    private static final String ENGINE_DEEPSEEK = "deepseek-intent-classifier";
    private static final String ENGINE_DEEPSEEK_UNAVAILABLE = "deepseek-intent-unavailable";
    private static final String DISCLAIMER = "AI 生成说明：基于规则与关键词解析，演示数据全虚构，非医疗诊断依据";
    private static final String DISCLAIMER_DEEPSEEK =
            "AI 生成说明：DeepSeek 仅做意图分类，数值与播报来自本地 MySQL 真实记录，演示数据全虚构，非医疗诊断依据";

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
            return buildByIntent(ruleDetect(q), elderId, ENGINE, DISCLAIMER);
        }
        if ("deepseek".equals(m)) {
            String intent = deepSeekIntentClient.classify(q);
            if (intent == null) {
                return new VoiceQueryResponse("UNKNOWN",
                        "DeepSeek 意图分类不可用（未配置 DEEPSEEK_API_KEY 或调用失败），请使用默认规则模式。",
                        null, ENGINE_DEEPSEEK_UNAVAILABLE, DISCLAIMER);
            }
            return buildByIntent(intent, elderId, ENGINE_DEEPSEEK, DISCLAIMER_DEEPSEEK);
        }
        // auto：有环境变量则尝试 DeepSeek 意图分类，失败自动降级规则引擎
        String intent = deepSeekIntentClient.classify(q);
        if (intent != null) {
            return buildByIntent(intent, elderId, ENGINE_DEEPSEEK, DISCLAIMER_DEEPSEEK);
        }
        return buildByIntent(ruleDetect(q), elderId, ENGINE, DISCLAIMER);
    }

    private String ruleDetect(String q) {
        if (q.contains("健康摘要") || q.contains("健康汇总") || q.contains("总结一下健康")
                || q.contains("健康状况") || q.contains("身体情况")) return "HEALTH_SUMMARY";
        if (q.contains("血压") || q.contains("高压") || q.contains("低压")) return "LATEST_BLOOD_PRESSURE";
        if (q.contains("心率") || q.contains("心跳")) return "LATEST_HEART_RATE";
        if (q.contains("血糖")) return "LATEST_BLOOD_GLUCOSE";
        if (q.contains("预约")) return "APPOINTMENT_QUERY";
        if (q.contains("订单") || q.contains("服务")) return "ORDER_QUERY";
        if (q.contains("帮助") || q.contains("能做什么") || q.contains("你好")) return "HELP";
        return "UNKNOWN";
    }

    private VoiceQueryResponse buildByIntent(String intent, Long elderId, String engine, String disclaimer) {
        switch (intent) {
            case "HEALTH_SUMMARY": {
                HealthRecord bp = healthService.latestBloodPressure(elderId);
                HealthRecord hr = healthService.getLatest(elderId, "HEART_RATE");
                HealthRecord gl = healthService.getLatest(elderId, "BLOOD_GLUCOSE");
                StringBuilder sb = new StringBuilder("AI 健康摘要：");
                sb.append(bp == null ? "暂无最近血压记录；"
                        : String.format("最近一次血压 %d 比 %d 毫米汞柱（%s）；",
                                bp.getSystolic(), bp.getDiastolic(), bp.getMeasuredAt().format(TIME_FMT)));
                sb.append(hr == null ? "暂无心率记录；"
                        : String.format("最近一次心率每分钟 %d 次（%s）；",
                                hr.getHeartRate(), hr.getMeasuredAt().format(TIME_FMT)));
                sb.append(gl == null ? "暂无血糖记录。"
                        : String.format("最近一次血糖 %s 毫摩尔每升（%s）。",
                                gl.getGlucoseValue(), gl.getMeasuredAt().format(TIME_FMT)));
                java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
                data.put("bloodPressure", bp == null ? null
                        : java.util.Map.of("systolic", bp.getSystolic(), "diastolic", bp.getDiastolic(),
                                "measuredAt", bp.getMeasuredAt().format(TIME_FMT)));
                data.put("heartRate", hr == null ? null
                        : java.util.Map.of("heartRate", hr.getHeartRate(), "measuredAt", hr.getMeasuredAt().format(TIME_FMT)));
                data.put("bloodGlucose", gl == null ? null
                        : java.util.Map.of("glucoseValue", gl.getGlucoseValue(), "measuredAt", gl.getMeasuredAt().format(TIME_FMT)));
                return new VoiceQueryResponse(intent, sb.toString(), data, engine, disclaimer);
            }
            case "LATEST_BLOOD_PRESSURE": {
                HealthRecord bp = healthService.latestBloodPressure(elderId);
                if (bp == null) {
                    return new VoiceQueryResponse(intent,
                            "暂未查到最近一次血压记录，请先上报测量值。", null, engine, disclaimer);
                }
                String answer = String.format("最近一次血压为 %d 比 %d 毫米汞柱，测量时间 %s。",
                        bp.getSystolic(), bp.getDiastolic(), bp.getMeasuredAt().format(TIME_FMT));
                return new VoiceQueryResponse(intent, answer, bp, engine, disclaimer);
            }
            case "LATEST_HEART_RATE": {
                HealthRecord hr = healthService.getLatest(elderId, "HEART_RATE");
                if (hr == null) {
                    return new VoiceQueryResponse(intent, "暂未查到心率记录。", null, engine, disclaimer);
                }
                return new VoiceQueryResponse(intent,
                        String.format("最近一次心率为每分钟 %d 次，测量时间 %s。",
                                hr.getHeartRate(), hr.getMeasuredAt().format(TIME_FMT)),
                        hr, engine, disclaimer);
            }
            case "LATEST_BLOOD_GLUCOSE": {
                HealthRecord gl = healthService.getLatest(elderId, "BLOOD_GLUCOSE");
                if (gl == null) {
                    return new VoiceQueryResponse(intent, "暂未查到血糖记录。", null, engine, disclaimer);
                }
                return new VoiceQueryResponse(intent,
                        String.format("最近一次血糖为 %s 毫摩尔每升，测量时间 %s。",
                                gl.getGlucoseValue(), gl.getMeasuredAt().format(TIME_FMT)),
                        gl, engine, disclaimer);
            }
            case "APPOINTMENT_QUERY": {
                List<Appointment> list = appointmentService.list(elderId);
                if (list.isEmpty()) {
                    return new VoiceQueryResponse(intent, "当前没有预约记录。", list, engine, disclaimer);
                }
                Appointment first = list.get(0);
                return new VoiceQueryResponse(intent,
                        String.format("最近一条预约是 %s，%s %s，状态 %s。",
                                first.getServiceType(), first.getServiceDate(), first.getTimeSlot(), first.getStatus()),
                        list, engine, disclaimer);
            }
            case "ORDER_QUERY": {
                List<ServiceOrder> list = orderService.list(null, elderId);
                if (list.isEmpty()) {
                    return new VoiceQueryResponse(intent, "当前没有服务订单。", list, engine, disclaimer);
                }
                ServiceOrder first = list.get(0);
                return new VoiceQueryResponse(intent,
                        String.format("最新服务订单为 %s，状态 %s。", first.getServiceType(), first.getStatus()),
                        list, engine, disclaimer);
            }
            case "HELP":
                return new VoiceQueryResponse(intent,
                        "我是 AI 语音助手，可以帮您查询最近一次血压、心率、血糖、预约和服务订单，也可以说「健康摘要」汇总最近记录。例如说：帮我查一下上次量的血压。",
                        null, engine, disclaimer);
            default:
                return new VoiceQueryResponse("UNKNOWN",
                        "没有识别到该问题。您可以说：帮我查一下上次量的血压，或说「健康摘要」。", null, engine, disclaimer);
        }
    }

    public record VoiceQueryResponse(String intent, String answer, Object data,
                                     String engine, String disclaimer) {}
}
