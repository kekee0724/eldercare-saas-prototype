package com.eldercare.service;

import com.eldercare.common.BusinessException;
import com.eldercare.dto.RequestDtos;
import com.eldercare.entity.ServiceOrder;
import com.eldercare.mapper.ServiceOrderMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class OrderService {
    private static final Map<String, String> NEXT_STATUS = Map.of(
            "PENDING", "ACCEPTED",
            "ACCEPTED", "IN_SERVICE",
            "IN_SERVICE", "COMPLETED");

    private final ServiceOrderMapper orderMapper;
    private final UserService userService;

    public OrderService(ServiceOrderMapper orderMapper, UserService userService) {
        this.orderMapper = orderMapper;
        this.userService = userService;
    }

    public List<ServiceOrder> list(String status, Long elderUserId) {
        return orderMapper.list(status, elderUserId);
    }

    public ServiceOrder get(Long id) {
        ServiceOrder order = orderMapper.findById(id);
        if (order == null) throw BusinessException.notFound("订单不存在: " + id);
        return order;
    }

    @Transactional
    public ServiceOrder create(RequestDtos.OrderCreate req) {
        userService.requireRole(req.familyUserId(), "FAMILY");
        userService.requireRole(req.elderUserId(), "ELDER");
        ServiceOrder order = new ServiceOrder();
        order.setOrderNo("EC-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + "-"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase());
        order.setFamilyUserId(req.familyUserId());
        order.setElderUserId(req.elderUserId());
        order.setServiceType(req.serviceType().trim());
        order.setTimeSlot(req.timeSlot().trim());
        order.setAddress(req.address().trim());
        order.setRemark(req.remark());
        order.setStatus("PENDING");
        orderMapper.insert(order);
        return order;
    }

    @Transactional
    public ServiceOrder transition(Long id, RequestDtos.OrderStatusUpdate req) {
        ServiceOrder order = get(id);
        String expected = NEXT_STATUS.get(order.getStatus());
        if (expected == null || !expected.equals(req.status())) {
            throw BusinessException.conflict("非法状态流转: " + order.getStatus() + " -> " + req.status());
        }
        Long caregiverUserId = req.caregiverUserId();
        if (caregiverUserId != null) {
            userService.requireRole(caregiverUserId, "CAREGIVER");
        } else if ("ACCEPTED".equals(req.status())) {
            throw BusinessException.badRequest("接单需指定 caregiverUserId");
        }
        orderMapper.updateStatus(id, req.status(), caregiverUserId);
        return get(id);
    }

    @Transactional
    public void assignCaregiver(Long id, Long caregiverUserId) {
        orderMapper.updateCaregiver(id, caregiverUserId);
    }
}
