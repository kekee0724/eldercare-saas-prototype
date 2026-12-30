package com.eldercare.service;

import com.eldercare.common.BusinessException;
import com.eldercare.dto.RequestDtos;
import com.eldercare.entity.CareTask;
import com.eldercare.entity.HealthRecord;
import com.eldercare.entity.ServiceOrder;
import com.eldercare.mapper.CareTaskMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

@Service
public class CareTaskService {
    private final CareTaskMapper careTaskMapper;
    private final HealthService healthService;
    private final OrderService orderService;
    private final UserService userService;

    public CareTaskService(CareTaskMapper careTaskMapper, HealthService healthService,
                           OrderService orderService, UserService userService) {
        this.careTaskMapper = careTaskMapper;
        this.healthService = healthService;
        this.orderService = orderService;
        this.userService = userService;
    }

    public List<CareTask> list(Long caregiverUserId, String status) {
        return careTaskMapper.list(caregiverUserId, status);
    }

    public CareTask get(Long id) {
        CareTask task = careTaskMapper.findById(id);
        if (task == null) throw BusinessException.notFound("护理任务不存在: " + id);
        return task;
    }

    @Transactional
    public CareTask accept(Long id, Long caregiverUserId) {
        CareTask task = get(id);
        if (caregiverUserId != null) {
            userService.requireRole(caregiverUserId, "CAREGIVER");
            if (!caregiverUserId.equals(task.getCaregiverUserId())) {
                throw BusinessException.badRequest("该任务不属于当前护理员");
            }
        }
        if (!"ASSIGNED".equals(task.getStatus())) {
            throw BusinessException.conflict("仅待接单任务可接单，当前状态=" + task.getStatus());
        }
        if (careTaskMapper.accept(id) != 1) {
            throw BusinessException.conflict("接单失败，请刷新后重试");
        }
        if (task.getOrderId() != null) {
            orderService.assignCaregiver(task.getOrderId(), task.getCaregiverUserId());
            orderService.transition(task.getOrderId(), new RequestDtos.OrderStatusUpdate("ACCEPTED", task.getCaregiverUserId()));
        }
        return get(id);
    }

    @Transactional
    public CareTask submitRecord(Long id, Long caregiverUserId, RequestDtos.TaskRecordSubmit req) {
        CareTask task = get(id);
        if (caregiverUserId != null && !caregiverUserId.equals(task.getCaregiverUserId())) {
            throw BusinessException.badRequest("该任务不属于当前护理员");
        }
        if (!"ACCEPTED".equals(task.getStatus())) {
            throw BusinessException.conflict("仅已接单任务可提交服务记录，当前状态=" + task.getStatus());
        }
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
        if (req.systolic() != null && req.diastolic() != null) {
            if (req.systolic() <= req.diastolic()) throw BusinessException.badRequest("收缩压必须大于舒张压");
            healthService.insertMeasured(task.getElderUserId(), HealthService.BLOOD_PRESSURE,
                    req.systolic(), req.diastolic(), null, null, now, "CARE_TASK");
        }
        if (req.heartRate() != null) {
            healthService.insertMeasured(task.getElderUserId(), "HEART_RATE",
                    null, null, req.heartRate(), null, now, "CARE_TASK");
        }
        BigDecimal glucose = req.glucoseValue();
        if (glucose != null) {
            healthService.insertMeasured(task.getElderUserId(), "BLOOD_GLUCOSE",
                    null, null, null, glucose, now, "CARE_TASK");
        }
        if (careTaskMapper.complete(id, req.serviceNote().trim(), req.systolic(), req.diastolic(),
                req.heartRate(), glucose) != 1) {
            throw BusinessException.conflict("提交服务记录失败");
        }
        if (task.getOrderId() != null) {
            // 先读取订单当前状态再按合法序列流转；避免捕获 BusinessException 后事务被标记 rollback-only 导致 UnexpectedRollbackException
            ServiceOrder order = orderService.get(task.getOrderId());
            String status = order.getStatus();
            if ("PENDING".equals(status)) {
                orderService.transition(task.getOrderId(), new RequestDtos.OrderStatusUpdate("ACCEPTED", task.getCaregiverUserId()));
                status = "ACCEPTED";
            }
            if ("ACCEPTED".equals(status)) {
                orderService.transition(task.getOrderId(), new RequestDtos.OrderStatusUpdate("IN_SERVICE", task.getCaregiverUserId()));
                status = "IN_SERVICE";
            }
            if ("IN_SERVICE".equals(status)) {
                orderService.transition(task.getOrderId(), new RequestDtos.OrderStatusUpdate("COMPLETED", task.getCaregiverUserId()));
            }
        }
        return get(id);
    }
}
