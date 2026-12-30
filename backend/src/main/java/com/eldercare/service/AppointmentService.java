package com.eldercare.service;

import com.eldercare.common.BusinessException;
import com.eldercare.dto.RequestDtos;
import com.eldercare.entity.Appointment;
import com.eldercare.mapper.AppointmentMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;

@Service
public class AppointmentService {
    private final AppointmentMapper appointmentMapper;
    private final StringRedisTemplate redisTemplate;
    private final UserService userService;
    private final String keyPrefix;
    private final long lockTtlSeconds;

    public AppointmentService(AppointmentMapper appointmentMapper,
                              StringRedisTemplate redisTemplate,
                              UserService userService,
                              @Value("${app.redis.key-prefix:eldercare}") String keyPrefix,
                              @Value("${app.redis.appointment-lock-ttl-seconds:600}") long lockTtlSeconds) {
        this.appointmentMapper = appointmentMapper;
        this.redisTemplate = redisTemplate;
        this.userService = userService;
        this.keyPrefix = keyPrefix;
        this.lockTtlSeconds = lockTtlSeconds;
    }

    public String lockKey(String requestKey) {
        return keyPrefix + ":appointment:lock:" + requestKey;
    }

    public List<Appointment> list(Long elderUserId) {
        return appointmentMapper.list(elderUserId);
    }

    /**
     * Redis 用途 2：SETNX 幂等锁防止家属预约重复提交。
     * 数据库 request_key 唯一索引作为最终兜底。
     */
    @Transactional
    public Appointment create(RequestDtos.AppointmentCreate req) {
        userService.requireRole(req.elderUserId(), "ELDER");
        userService.requireRole(req.familyUserId(), "FAMILY");
        String lockKey = lockKey(req.requestKey().trim());
        Boolean acquired;
        try {
            acquired = redisTemplate.opsForValue().setIfAbsent(
                    lockKey, "1", Duration.ofSeconds(lockTtlSeconds));
        } catch (Exception ex) {
            throw BusinessException.conflict("预约防重服务暂不可用，请稍后重试");
        }
        if (!Boolean.TRUE.equals(acquired)) {
            throw BusinessException.conflict("重复预约请求已拦截（requestKey=" + req.requestKey() + "）");
        }
        Appointment appointment = new Appointment();
        appointment.setRequestKey(req.requestKey().trim());
        appointment.setElderUserId(req.elderUserId());
        appointment.setFamilyUserId(req.familyUserId());
        appointment.setServiceType(req.serviceType().trim());
        appointment.setServiceDate(req.serviceDate());
        appointment.setTimeSlot(req.timeSlot().trim());
        appointment.setAddress(req.address().trim());
        appointment.setRemark(req.remark());
        appointment.setStatus("BOOKED");
        try {
            appointmentMapper.insert(appointment);
        } catch (Exception ex) {
            releaseLock(req.requestKey());
            throw ex;
        }
        return appointment;
    }

    @Transactional
    public void cancel(Long id) {
        Appointment appointment = appointmentMapper.findById(id);
        if (appointment == null) throw BusinessException.notFound("预约不存在: " + id);
        appointmentMapper.deleteById(id);
        releaseLock(appointment.getRequestKey());
    }

    public void releaseLock(String requestKey) {
        try {
            redisTemplate.delete(lockKey(requestKey));
        } catch (Exception ignored) {
            // 锁由 TTL 自动过期
        }
    }
}
