package com.eldercare.service;

import com.eldercare.common.BusinessException;
import com.eldercare.dto.RequestDtos;
import com.eldercare.entity.HealthRecord;
import com.eldercare.entity.IotDevice;
import com.eldercare.entity.Notification;
import com.eldercare.entity.SysUser;
import com.eldercare.mapper.IotDeviceMapper;
import com.eldercare.mapper.NotificationMapper;
import com.eldercare.mapper.UserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 补充 12：IoT 服务端接入（设备心跳在线状态 + 血压计上报 + 异常阈值家属站内通知）。
 * 上报复用 HealthService：写 health_record 并刷新 Redis 最新血压缓存，语音查询立即读到新值。
 * 阈值仅为演示规则，非医疗诊断标准；告警仅落站内 notification 表，不发送短信/APP 推送。
 */
@Service
public class IotService {
    private static final Logger log = LoggerFactory.getLogger(IotService.class);

    public record ReadingResult(HealthRecord record, IotDevice device, AlertResult alert) {}
    public record AlertResult(String alertType, String severity, String title, String content,
                              List<Long> familyUserIds, List<Long> notificationIds) {}

    private final IotDeviceMapper iotDeviceMapper;
    private final NotificationMapper notificationMapper;
    private final UserMapper userMapper;
    private final HealthService healthService;
    private final StringRedisTemplate redisTemplate;
    private final String keyPrefix;
    private final long heartbeatTtlSeconds;
    private final int highSystolic;
    private final int highDiastolic;
    private final int lowSystolic;
    private final int lowDiastolic;

    public IotService(IotDeviceMapper iotDeviceMapper,
                      NotificationMapper notificationMapper,
                      UserMapper userMapper,
                      HealthService healthService,
                      StringRedisTemplate redisTemplate,
                      @Value("${app.redis.key-prefix:eldercare}") String keyPrefix,
                      @Value("${app.iot.heartbeat-ttl-seconds:90}") long heartbeatTtlSeconds,
                      @Value("${app.iot.thresholds.high-systolic:140}") int highSystolic,
                      @Value("${app.iot.thresholds.high-diastolic:90}") int highDiastolic,
                      @Value("${app.iot.thresholds.low-systolic:90}") int lowSystolic,
                      @Value("${app.iot.thresholds.low-diastolic:60}") int lowDiastolic) {
        this.iotDeviceMapper = iotDeviceMapper;
        this.notificationMapper = notificationMapper;
        this.userMapper = userMapper;
        this.healthService = healthService;
        this.redisTemplate = redisTemplate;
        this.keyPrefix = keyPrefix;
        this.heartbeatTtlSeconds = heartbeatTtlSeconds;
        this.highSystolic = highSystolic;
        this.highDiastolic = highDiastolic;
        this.lowSystolic = lowSystolic;
        this.lowDiastolic = lowDiastolic;
    }

    public String heartbeatKey(String deviceId) {
        return keyPrefix + ":iot:heartbeat:" + deviceId;
    }

    /** Redis 用途 3：设备心跳在线状态，TTL 90s；过期即视为离线。MySQL 记录最后心跳时间。 */
    @Transactional
    public IotDevice heartbeat(RequestDtos.IotHeartbeat req) {
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
        String type = req.deviceType() == null || req.deviceType().isBlank()
                ? "BLOOD_PRESSURE_MONITOR" : req.deviceType();
        iotDeviceMapper.upsertHeartbeat(req.deviceId(), req.elderUserId(), type, req.model(), now);
        Map<String, Object> payload = new HashMap<>();
        payload.put("deviceId", req.deviceId());
        payload.put("elderUserId", req.elderUserId());
        payload.put("onlineAt", now.toString());
        try {
            redisTemplate.opsForValue().set(heartbeatKey(req.deviceId()),
                    now.toString(), Duration.ofSeconds(heartbeatTtlSeconds));
        } catch (Exception ex) {
            log.warn("Redis heartbeat write failed: {}", ex.getMessage());
        }
        IotDevice device = iotDeviceMapper.findById(req.deviceId());
        device.setOnline(true);
        return device;
    }

    public List<IotDevice> listDevices() {
        List<IotDevice> devices = iotDeviceMapper.list();
        for (IotDevice d : devices) {
            boolean online;
            try {
                online = Boolean.TRUE.equals(redisTemplate.hasKey(heartbeatKey(d.getDeviceId())));
            } catch (Exception ex) {
                log.warn("Redis heartbeat read failed: {}", ex.getMessage());
                online = false;
            }
            d.setOnline(online);
        }
        return devices;
    }

    @Transactional
    public ReadingResult reportReading(RequestDtos.IotReading req) {
        String recordType = req.recordType() == null || req.recordType().isBlank()
                ? HealthService.BLOOD_PRESSURE : req.recordType();
        if (!HealthService.SUPPORTED_TYPES.contains(recordType)) {
            throw BusinessException.badRequest("未知健康数据类型: " + recordType);
        }
        if (HealthService.BLOOD_PRESSURE.equals(recordType)
                && (req.systolic() == null || req.diastolic() == null || req.systolic() <= req.diastolic())) {
            throw BusinessException.badRequest("血压记录需提供收缩压与舒张压，且收缩压必须大于舒张压");
        }
        String protocol = req.protocol() == null || req.protocol().isBlank() ? "HTTP" : req.protocol();
        heartbeat(new RequestDtos.IotHeartbeat(req.deviceId(), req.elderUserId(),
                "HEALTH_MULTI_MONITOR", req.model()));

        String source = ("IOT:" + protocol + ":" + req.deviceId()).substring(0,
                Math.min(32, ("IOT:" + protocol + ":" + req.deviceId()).length()));
        HealthRecord record = healthService.insertMeasured(
                req.elderUserId(), recordType, req.systolic(), req.diastolic(), req.heartRate(),
                req.glucoseValue(), req.glucoseContext(), req.spo2(), req.temperature(),
                req.measuredAt(), source);

        AlertResult alert = evaluateAndNotify(record, req.deviceId(), protocol);
        return new ReadingResult(record, iotDeviceMapper.findById(req.deviceId()), alert);
    }

    /** 演示阈值规则：仅写家属站内通知记录，非短信/APP 推送，非医疗诊断。 */
    private AlertResult evaluateAndNotify(HealthRecord record, String deviceId, String protocol) {
        String alertType = null;
        String severity = "WARN";
        String title = null;
        String content = null;
        String valueText = null;
        String typeLabel = null;
        switch (record.getRecordType()) {
            case HealthService.BLOOD_PRESSURE -> {
                typeLabel = "血压";
                valueText = record.getSystolic() + "/" + record.getDiastolic() + " mmHg";
                if (record.getSystolic() >= highSystolic || record.getDiastolic() >= highDiastolic) {
                    alertType = "BLOOD_PRESSURE_HIGH";
                    severity = "HIGH";
                    title = "血压偏高阈值提醒（演示）";
                    content = "超过演示阈值 " + highSystolic + "/" + highDiastolic;
                } else if (record.getSystolic() < lowSystolic || record.getDiastolic() < lowDiastolic) {
                    alertType = "BLOOD_PRESSURE_LOW";
                    title = "血压偏低阈值提醒（演示）";
                    content = "低于演示阈值 " + lowSystolic + "/" + lowDiastolic;
                }
            }
            case HealthService.BLOOD_GLUCOSE -> {
                typeLabel = "血糖";
                valueText = record.getGlucoseValue() + " mmol/L（"
                        + ("POSTPRANDIAL".equals(record.getGlucoseContext()) ? "餐后" : "空腹") + "）";
                double g = record.getGlucoseValue().doubleValue();
                boolean post = "POSTPRANDIAL".equals(record.getGlucoseContext());
                if (g >= (post ? 10.0 : 7.0)) {
                    alertType = "BLOOD_GLUCOSE_HIGH";
                    title = "血糖偏高阈值提醒（演示）";
                    content = "超过演示阈值 " + (post ? "10.0" : "7.0") + " mmol/L";
                } else if (g < 3.9) {
                    alertType = "BLOOD_GLUCOSE_LOW";
                    title = "血糖偏低阈值提醒（演示）";
                    content = "低于演示阈值 3.9 mmol/L";
                }
            }
            case HealthService.BLOOD_OXYGEN -> {
                typeLabel = "血氧";
                valueText = record.getSpo2() + "%";
                if (record.getSpo2() < 95) {
                    alertType = "BLOOD_OXYGEN_LOW";
                    severity = "HIGH";
                    title = "血氧偏低阈值提醒（演示）";
                    content = "低于演示阈值 95%";
                }
            }
            case HealthService.BODY_TEMPERATURE -> {
                typeLabel = "体温";
                valueText = record.getTemperature() + " ℃";
                if (record.getTemperature().compareTo(new java.math.BigDecimal("37.5")) >= 0) {
                    alertType = "BODY_TEMPERATURE_HIGH";
                    title = "体温偏高阈值提醒（演示）";
                    content = "达到或超过演示阈值 37.5℃";
                } else if (record.getTemperature().compareTo(new java.math.BigDecimal("35.5")) < 0) {
                    alertType = "BODY_TEMPERATURE_LOW";
                    title = "体温偏低阈值提醒（演示）";
                    content = "低于演示阈值 35.5℃";
                }
            }
            case HealthService.HEART_RATE -> {
                typeLabel = "心率";
                valueText = record.getHeartRate() + " 次/分";
                if (record.getHeartRate() > 100) {
                    alertType = "HEART_RATE_HIGH";
                    title = "心率偏快阈值提醒（演示）";
                    content = "超过演示阈值 100 次/分";
                } else if (record.getHeartRate() < 55) {
                    alertType = "HEART_RATE_LOW";
                    title = "心率偏慢阈值提醒（演示）";
                    content = "低于演示阈值 55 次/分";
                }
            }
            default -> { return null; }
        }
        if (alertType == null) {
            return null;
        }
        String finalContent = "设备 " + deviceId + "（" + protocol + "）上报" + typeLabel + " "
                + valueText + "，" + content + "；测量时间 " + record.getMeasuredAt()
                + "。仅站内通知记录，非医疗诊断依据。";
        List<SysUser> families = userMapper.findFamilyByElder(record.getElderUserId());
        List<Long> familyIds = new ArrayList<>();
        List<Long> notificationIds = new ArrayList<>();
        for (SysUser family : families) {
            Notification n = new Notification();
            n.setFamilyUserId(family.getId());
            n.setElderUserId(record.getElderUserId());
            n.setDeviceId(deviceId);
            n.setAlertType(alertType);
            n.setSeverity(severity);
            n.setTitle(title);
            n.setContent(finalContent);
            n.setStatus("UNREAD");
            notificationMapper.insert(n);
            familyIds.add(family.getId());
            notificationIds.add(n.getId());
        }
        return new AlertResult(alertType, severity, title, finalContent, familyIds, notificationIds);
    }
}
