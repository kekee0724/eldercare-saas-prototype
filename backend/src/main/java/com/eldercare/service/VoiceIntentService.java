package com.eldercare.service;

import com.eldercare.entity.Appointment;
import com.eldercare.entity.HealthRecord;
import com.eldercare.entity.ServiceOrder;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 原型级语音意图解析：规则 + 关键词匹配，不调用大模型。
 * 实际设备端由 SpeechRecognizer 转写后 POST 到 /api/voice/query，返回 answer 供 TTS 播报。
 */
@Service
public class VoiceIntentService {
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm");
    private static final String ENGINE = "rule-keywords-prototype";
    private static final String DISCLAIMER = "原型说明：基于规则与关键词解析，演示数据全虚构，非医疗诊断依据";

    private final HealthService healthService;
    private final AppointmentService appointmentService;
    private final OrderService orderService;

    public VoiceIntentService(HealthService healthService,
                              AppointmentService appointmentService,
                              OrderService orderService) {
        this.healthService = healthService;
        this.appointmentService = appointmentService;
        this.orderService = orderService;
    }

    public VoiceQueryResponse query(String text, Long elderUserId) {
        String q = text == null ? "" : text.trim();
        Long elderId = elderUserId == null ? 1L : elderUserId;

        if (q.contains("血压") || q.contains("高压") || q.contains("低压")) {
            HealthRecord bp = healthService.latestBloodPressure(elderId);
            if (bp == null) {
                return new VoiceQueryResponse("LATEST_BLOOD_PRESSURE",
                        "暂未查到最近一次血压记录，请先上报测量值。", null, ENGINE, DISCLAIMER);
            }
            String answer = String.format("最近一次血压为 %d 比 %d 毫米汞柱，测量时间 %s。",
                    bp.getSystolic(), bp.getDiastolic(), bp.getMeasuredAt().format(TIME_FMT));
            return new VoiceQueryResponse("LATEST_BLOOD_PRESSURE", answer, bp, ENGINE, DISCLAIMER);
        }
        if (q.contains("心率") || q.contains("心跳")) {
            HealthRecord hr = healthService.getLatest(elderId, "HEART_RATE");
            if (hr == null) {
                return new VoiceQueryResponse("LATEST_HEART_RATE", "暂未查到心率记录。", null, ENGINE, DISCLAIMER);
            }
            return new VoiceQueryResponse("LATEST_HEART_RATE",
                    String.format("最近一次心率为每分钟 %d 次，测量时间 %s。",
                            hr.getHeartRate(), hr.getMeasuredAt().format(TIME_FMT)),
                    hr, ENGINE, DISCLAIMER);
        }
        if (q.contains("血糖")) {
            HealthRecord gl = healthService.getLatest(elderId, "BLOOD_GLUCOSE");
            if (gl == null) {
                return new VoiceQueryResponse("LATEST_BLOOD_GLUCOSE", "暂未查到血糖记录。", null, ENGINE, DISCLAIMER);
            }
            return new VoiceQueryResponse("LATEST_BLOOD_GLUCOSE",
                    String.format("最近一次血糖为 %s 毫摩尔每升，测量时间 %s。",
                            gl.getGlucoseValue(), gl.getMeasuredAt().format(TIME_FMT)),
                    gl, ENGINE, DISCLAIMER);
        }
        if (q.contains("预约")) {
            List<Appointment> list = appointmentService.list(elderId);
            if (list.isEmpty()) {
                return new VoiceQueryResponse("APPOINTMENT_QUERY", "当前没有预约记录。", list, ENGINE, DISCLAIMER);
            }
            Appointment first = list.get(0);
            return new VoiceQueryResponse("APPOINTMENT_QUERY",
                    String.format("最近一条预约是 %s，%s %s，状态 %s。",
                            first.getServiceType(), first.getServiceDate(), first.getTimeSlot(), first.getStatus()),
                    list, ENGINE, DISCLAIMER);
        }
        if (q.contains("订单") || q.contains("服务")) {
            List<ServiceOrder> list = orderService.list(null, elderId);
            if (list.isEmpty()) {
                return new VoiceQueryResponse("ORDER_QUERY", "当前没有服务订单。", list, ENGINE, DISCLAIMER);
            }
            ServiceOrder first = list.get(0);
            return new VoiceQueryResponse("ORDER_QUERY",
                    String.format("最新服务订单为 %s，状态 %s。", first.getServiceType(), first.getStatus()),
                    list, ENGINE, DISCLAIMER);
        }
        if (q.contains("帮助") || q.contains("能做什么") || q.contains("你好")) {
            return new VoiceQueryResponse("HELP",
                    "我可以帮您查询最近一次血压、心率、血糖、预约和服务订单。例如说：帮我查一下上次量的血压。",
                    null, ENGINE, DISCLAIMER);
        }
        return new VoiceQueryResponse("UNKNOWN",
                "没有识别到该问题。您可以说：帮我查一下上次量的血压。", null, ENGINE, DISCLAIMER);
    }

    public record VoiceQueryResponse(String intent, String answer, Object data,
                                     String engine, String disclaimer) {}
}
