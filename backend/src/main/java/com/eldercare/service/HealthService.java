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

    public String latestCacheKey(Long elderUserId, String recordType) {
        return keyPrefix + ":health:latest:" + recordType + ":" + elderUserId;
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

    public HealthRecord latestBloodPressure(Long elderUserId) {
        return getLatest(elderUserId, BLOOD_PRESSURE);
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
        record.setMeasuredAt(req.measuredAt() == null ? LocalDateTime.now(ZoneId.of("Asia/Shanghai")) : req.measuredAt());
        record.setSource(req.source() == null || req.source().isBlank() ? "DEMO" : req.source());
        healthRecordMapper.insert(record);

        // 写库后主动刷新最新值缓存，仅当新记录时间不早于缓存时间
        if (BLOOD_PRESSURE.equals(record.getRecordType())) {
            try {
                String key = latestCacheKey(req.elderUserId(), BLOOD_PRESSURE);
                HealthRecord current = getLatest(req.elderUserId(), BLOOD_PRESSURE);
                if (current == null || !record.getMeasuredAt().isBefore(current.getMeasuredAt())) {
                    redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(record),
                            Duration.ofSeconds(latestTtlSeconds));
                }
            } catch (Exception ex) {
                log.warn("Redis latest cache refresh failed: {}", ex.getMessage());
            }
        }
        return record;
    }

    @Transactional
    public HealthRecord insertMeasured(Long elderUserId, String recordType, Integer systolic,
                                       Integer diastolic, Integer heartRate,
                                       java.math.BigDecimal glucoseValue, LocalDateTime measuredAt,
                                       String source) {
        RequestDtos.HealthRecordCreate req = new RequestDtos.HealthRecordCreate(
                elderUserId, recordType, systolic, diastolic, heartRate, glucoseValue, measuredAt, source);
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
            }
            case "HEART_RATE" -> {
                if (req.heartRate() == null) throw BusinessException.badRequest("心率记录需提供 heartRate");
            }
            case "BLOOD_GLUCOSE" -> {
                if (req.glucoseValue() == null) throw BusinessException.badRequest("血糖记录需提供 glucoseValue");
            }
            default -> throw BusinessException.badRequest("未知健康数据类型: " + req.recordType());
        }
    }
}
