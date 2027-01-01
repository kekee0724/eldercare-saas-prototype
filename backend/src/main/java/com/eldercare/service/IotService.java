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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DuplicateKeyException;
import com.eldercare.config.TenantContext;
import com.eldercare.mapper.HealthRecordMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;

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

    public record ReadingResult(HealthRecord record, IotDevice device, AlertResult alert,
                                String requestId, String payloadDigest, boolean idempotentReplay,
                                String ingestStatus, Long exceptionTicketId) {
        public ReadingResult(HealthRecord record, IotDevice device, AlertResult alert) {
            this(record, device, alert, null, null, false, "ACCEPTED", null);
        }
    }
    public record ExceptionTicket(Long id, String requestId, String deviceId, Long elderUserId,
                                  String reason, String expectedDigest, String actualDigest,
                                  String status, String resolution, String createdAt, String resolvedAt) {}
    public record AlertResult(String alertType, String severity, String title, String content,
                              List<Long> familyUserIds, List<Long> notificationIds) {}

    private final IotDeviceMapper iotDeviceMapper;
    private final NotificationMapper notificationMapper;
    private final UserMapper userMapper;
    private final HealthService healthService;
    private final JdbcTemplate jdbc;
    private final HealthRecordMapper healthRecordMapper;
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
                      JdbcTemplate jdbc,
                      HealthRecordMapper healthRecordMapper,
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
        this.jdbc = jdbc;
        this.healthRecordMapper = healthRecordMapper;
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

    /** 规范化载荷摘要：字段顺序固定、数值去尾零，同一上报重试得到同一摘要。 */
    static String payloadDigest(RequestDtos.IotReading req, String recordType, String protocol) {
        String canonical = String.join("|",
                String.valueOf(req.deviceId()), String.valueOf(req.elderUserId()), recordType, protocol,
                String.valueOf(req.systolic()), String.valueOf(req.diastolic()), String.valueOf(req.heartRate()),
                req.glucoseValue() == null ? "null" : req.glucoseValue().stripTrailingZeros().toPlainString(),
                String.valueOf(req.glucoseContext()), String.valueOf(req.spo2()),
                req.temperature() == null ? "null" : req.temperature().stripTrailingZeros().toPlainString(),
                String.valueOf(req.measuredAt()));
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("摘要计算失败", ex);
        }
    }

    /**
     * IoT 上报幂等：requestId + 载荷摘要。
     * 同键同摘要重放直接返回首次记录，不再写健康记录/通知/心跳（无副作用）；
     * 同键异摘要视为冲突，建异常工单（可查可处理）且不落新健康记录；
     * 未带 requestId 的旧客户端由服务端生成唯一键，保持原行为。
     */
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
        String requestId = req.requestId() == null || req.requestId().isBlank()
                ? "srv-" + UUID.randomUUID() : req.requestId().trim();
        String digest = payloadDigest(req, recordType, protocol);
        String tenant = TenantContext.get();

        List<Map<String, Object>> existing = jdbc.queryForList(
                "SELECT payload_digest, health_record_id FROM iot_ingest_request WHERE tenant_id=? AND request_id=?",
                tenant, requestId);
        if (!existing.isEmpty()) {
            String expected = String.valueOf(existing.get(0).get("payload_digest"));
            Long recordId = existing.get(0).get("health_record_id") == null ? null
                    : ((Number) existing.get(0).get("health_record_id")).longValue();
            HealthRecord first = recordId == null ? null : healthRecordMapper.selectById(recordId);
            if (expected.equals(digest)) {
                return new ReadingResult(first, iotDeviceMapper.findById(req.deviceId()), null,
                        requestId, digest, true, "ACCEPTED", null);
            }
            Long ticketId = createConflictTicket(tenant, requestId, req, expected, digest);
            return new ReadingResult(first, iotDeviceMapper.findById(req.deviceId()), null,
                    requestId, digest, false, "CONFLICT", ticketId);
        }

        heartbeat(new RequestDtos.IotHeartbeat(req.deviceId(), req.elderUserId(),
                "HEALTH_MULTI_MONITOR", req.model()));
        String source = ("IOT:" + protocol + ":" + req.deviceId()).substring(0,
                Math.min(32, ("IOT:" + protocol + ":" + req.deviceId()).length()));
        HealthRecord record = healthService.insertMeasured(
                req.elderUserId(), recordType, req.systolic(), req.diastolic(), req.heartRate(),
                req.glucoseValue(), req.glucoseContext(), req.spo2(), req.temperature(),
                req.measuredAt(), source);
        try {
            jdbc.update("INSERT INTO iot_ingest_request (tenant_id, request_id, payload_digest, device_id, elder_user_id, health_record_id, status) VALUES (?,?,?,?,?,?,'ACCEPTED')",
                    tenant, requestId, digest, req.deviceId(), req.elderUserId(), record.getId());
        } catch (DuplicateKeyException dup) {
            // 并发同键：唯一键兜底，事务回滚本次健康记录，客户端重试将走重放/冲突分支
            throw BusinessException.badRequest("requestId 并发冲突，请以相同 requestId 重试: " + requestId);
        }
        AlertResult alert = evaluateAndNotify(record, req.deviceId(), protocol);
        return new ReadingResult(record, iotDeviceMapper.findById(req.deviceId()), alert,
                requestId, digest, false, "ACCEPTED", null);
    }

    private Long createConflictTicket(String tenant, String requestId, RequestDtos.IotReading req,
                                      String expected, String actual) {
        jdbc.update("INSERT IGNORE INTO iot_exception_ticket (tenant_id, request_id, device_id, elder_user_id, reason, expected_digest, actual_digest, status) VALUES (?,?,?,?, 'REQUEST_ID_PAYLOAD_CONFLICT', ?, ?, 'OPEN')",
                tenant, requestId, req.deviceId(), req.elderUserId(), expected, actual);
        return jdbc.queryForObject(
                "SELECT id FROM iot_exception_ticket WHERE tenant_id=? AND request_id=? AND actual_digest=?",
                Long.class, tenant, requestId, actual);
    }

    public List<ExceptionTicket> listExceptionTickets(String status) {
        String tenant = TenantContext.get();
        String sql = "SELECT id, request_id, device_id, elder_user_id, reason, expected_digest, actual_digest, status, resolution, created_at, resolved_at FROM iot_exception_ticket WHERE tenant_id=?"
                + (status == null || status.isBlank() ? "" : " AND status=?")
                + " ORDER BY id DESC LIMIT 100";
        List<Map<String, Object>> rows = (status == null || status.isBlank())
                ? jdbc.queryForList(sql, tenant) : jdbc.queryForList(sql, tenant, status);
        return rows.stream().map(r -> new ExceptionTicket(
                ((Number) r.get("id")).longValue(), (String) r.get("request_id"), (String) r.get("device_id"),
                ((Number) r.get("elder_user_id")).longValue(), (String) r.get("reason"),
                (String) r.get("expected_digest"), (String) r.get("actual_digest"), (String) r.get("status"),
                (String) r.get("resolution"), String.valueOf(r.get("created_at")),
                r.get("resolved_at") == null ? null : String.valueOf(r.get("resolved_at")))).toList();
    }

    @Transactional
    public ExceptionTicket resolveExceptionTicket(Long id, String resolution) {
        int updated = jdbc.update(
                "UPDATE iot_exception_ticket SET status='RESOLVED', resolution=?, resolved_at=CURRENT_TIMESTAMP WHERE tenant_id=? AND id=? AND status='OPEN'",
                resolution == null || resolution.isBlank() ? "已人工核对，以首次上报为准" : resolution,
                TenantContext.get(), id);
        if (updated == 0) {
            throw BusinessException.badRequest("工单不存在或已处理: " + id);
        }
        return listExceptionTickets(null).stream().filter(t -> t.id().equals(id)).findFirst()
                .orElseThrow(() -> BusinessException.badRequest("工单不存在: " + id));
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
