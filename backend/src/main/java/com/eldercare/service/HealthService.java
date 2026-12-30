package com.eldercare.service;

import com.eldercare.common.BusinessException;
import com.eldercare.dto.RequestDtos;
import com.eldercare.entity.HealthRecord;
import com.eldercare.mapper.HealthRecordMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

@Service
public class HealthService {
    private static final Logger log = LoggerFactory.getLogger(HealthService.class);
    public static final String BLOOD_PRESSURE = "BLOOD_PRESSURE";

    private final HealthRecordMapper healthRecordMapper;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final String keyPrefix;
    private final long latestTtlSeconds;

    public HealthService(HealthRecordMapper healthRecordMapper,
                         StringRedisTemplate redisTemplate,
                         ObjectMapper objectMapper,
                         @Value("${app.redis.key-prefix:eldercare}") String keyPrefix,
                         @Value("${app.redis.health-latest-ttl-seconds:1800}") long latestTtlSeconds) {
        this.healthRecordMapper = healthRecordMapper;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.keyPrefix = keyPrefix;
        this.latestTtlSeconds = latestTtlSeconds;
    }

    /** 缓存键含租户，避免同一长辈编号在多机构场景下串用最新值缓存。 */
    public String latestCacheKey(Long elderUserId, String recordType) {
        return keyPrefix + ":health:latest:" + com.eldercare.config.TenantContext.get()
                + ":" + recordType + ":" + elderUserId;
    }

    /**
     * Redis 用途 1：健康数据最新值缓存。缓存命中直接返回，未命中查 MySQL 并回填。
     */
    public HealthRecord getLatest(Long elderUserId, String recordType) {
        String key = latestCacheKey(elderUserId, recordType);
        try {
            String cached = redisTemplate.opsForValue().get(key);
            if (cached != null && !cached.isBlank()) {
                return objectMapper.readValue(cached, HealthRecord.class);
            }
        } catch (Exception ex) {
            log.warn("Redis latest cache read failed, fallback to MySQL: {}", ex.getMessage());
        }
        HealthRecord latest = healthRecordMapper.findLatest(elderUserId, recordType);
        if (latest != null) {
            try {
                redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(latest),
                        Duration.ofSeconds(latestTtlSeconds));
            } catch (Exception ex) {
                log.warn("Redis latest cache write failed: {}", ex.getMessage());
            }
        }
        return latest;
    }

    public static final String BLOOD_GLUCOSE = "BLOOD_GLUCOSE";
    public static final String BLOOD_OXYGEN = "BLOOD_OXYGEN";
    public static final String BODY_TEMPERATURE = "BODY_TEMPERATURE";
    public static final String HEART_RATE = "HEART_RATE";
    public static final java.util.Set<String> SUPPORTED_TYPES = java.util.Set.of(
            BLOOD_PRESSURE, BLOOD_GLUCOSE, BLOOD_OXYGEN, BODY_TEMPERATURE, HEART_RATE);

    public HealthRecord latestBloodPressure(Long elderUserId) {
        return getLatest(elderUserId, BLOOD_PRESSURE);
    }

    public HealthRecord latestOf(Long elderUserId, String recordType) {
        if (!SUPPORTED_TYPES.contains(recordType)) {
            throw BusinessException.badRequest("未知健康数据类型: " + recordType);
        }
        return getLatest(elderUserId, recordType);
    }

    public List<HealthRecord> list(Long elderUserId, String recordType, Integer limit) {
        int safeLimit = limit == null ? 50 : Math.min(Math.max(limit, 1), 200);
        return healthRecordMapper.list(elderUserId, recordType, safeLimit);
    }

    @Transactional
    public HealthRecord submit(RequestDtos.HealthRecordCreate req) {
        validate(req);
        HealthRecord record = new HealthRecord();
        record.setElderUserId(req.elderUserId());
        record.setRecordType(req.recordType());
        record.setSystolic(req.systolic());
        record.setDiastolic(req.diastolic());
        record.setHeartRate(req.heartRate());
        record.setGlucoseValue(req.glucoseValue());
        record.setGlucoseContext(req.glucoseContext());
        record.setSpo2(req.spo2());
        record.setTemperature(req.temperature());
        record.setMeasuredAt(req.measuredAt() == null ? LocalDateTime.now(ZoneId.of("Asia/Shanghai")) : req.measuredAt());
        record.setSource(req.source() == null || req.source().isBlank() ? "DEMO" : req.source());
        healthRecordMapper.insert(record);

        // 写库后主动刷新该指标最新值缓存，仅当新记录时间不早于缓存时间
        try {
            String key = latestCacheKey(req.elderUserId(), record.getRecordType());
            HealthRecord current = getLatest(req.elderUserId(), record.getRecordType());
            if (current == null || !record.getMeasuredAt().isBefore(current.getMeasuredAt())) {
                redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(record),
                        Duration.ofSeconds(latestTtlSeconds));
            }
        } catch (Exception ex) {
            log.warn("Redis latest cache refresh failed: {}", ex.getMessage());
        }
        return record;
    }

    @Transactional
    public HealthRecord insertMeasured(Long elderUserId, String recordType, Integer systolic,
                                       Integer diastolic, Integer heartRate,
                                       java.math.BigDecimal glucoseValue, LocalDateTime measuredAt,
                                       String source) {
        return insertMeasured(elderUserId, recordType, systolic, diastolic, heartRate, glucoseValue,
                null, null, null, measuredAt, source);
    }

    @Transactional
    public HealthRecord insertMeasured(Long elderUserId, String recordType, Integer systolic,
                                       Integer diastolic, Integer heartRate,
                                       java.math.BigDecimal glucoseValue, String glucoseContext,
                                       Integer spo2, java.math.BigDecimal temperature,
                                       LocalDateTime measuredAt, String source) {
        RequestDtos.HealthRecordCreate req = new RequestDtos.HealthRecordCreate(
                elderUserId, recordType, systolic, diastolic, heartRate, glucoseValue,
                glucoseContext, spo2, temperature, measuredAt, source);
        return submit(req);
    }

    private void validate(RequestDtos.HealthRecordCreate req) {
        switch (req.recordType()) {
            case BLOOD_PRESSURE -> {
                if (req.systolic() == null || req.diastolic() == null) {
                    throw BusinessException.badRequest("血压记录需提供收缩压与舒张压");
                }
                if (req.systolic() <= req.diastolic()) {
                    throw BusinessException.badRequest("收缩压必须大于舒张压");
                }
                if (req.systolic() < 60 || req.systolic() > 250 || req.diastolic() < 40 || req.diastolic() > 180) {
                    throw BusinessException.badRequest("血压数值超出演示范围");
                }
            }
            case HEART_RATE -> {
                if (req.heartRate() == null || req.heartRate() < 30 || req.heartRate() > 220) {
                    throw BusinessException.badRequest("心率需提供并处于 30~220 次/分");
                }
            }
            case BLOOD_GLUCOSE -> {
                if (req.glucoseValue() == null || req.glucoseValue().compareTo(java.math.BigDecimal.ONE) < 0
                        || req.glucoseValue().compareTo(new java.math.BigDecimal("30.0")) > 0) {
                    throw BusinessException.badRequest("血糖需提供并处于 1.0~30.0 mmol/L");
                }
                if (req.glucoseContext() != null && !req.glucoseContext().isBlank()
                        && !"FASTING".equals(req.glucoseContext()) && !"POSTPRANDIAL".equals(req.glucoseContext())) {
                    throw BusinessException.badRequest("血糖测量状态必须是空腹或餐后");
                }
            }
            case BLOOD_OXYGEN -> {
                if (req.spo2() == null || req.spo2() < 50 || req.spo2() > 100) {
                    throw BusinessException.badRequest("血氧需提供并处于 50~100%");
                }
            }
            case BODY_TEMPERATURE -> {
                if (req.temperature() == null || req.temperature().compareTo(new java.math.BigDecimal("34.0")) < 0
                        || req.temperature().compareTo(new java.math.BigDecimal("43.0")) > 0) {
                    throw BusinessException.badRequest("体温需提供并处于 34.0~43.0℃");
                }
            }
            default -> throw BusinessException.badRequest("未知健康数据类型: " + req.recordType());
        }
    }
}
