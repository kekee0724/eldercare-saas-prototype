package com.eldercare.service;

import com.eldercare.common.BusinessException;
import com.eldercare.config.TenantContext;
import com.eldercare.dto.RequestDtos;
import com.eldercare.entity.ServiceOrder;
import com.eldercare.mapper.ServiceOrderMapper;
import com.eldercare.security.AuthService;
import org.springframework.jdbc.core.JdbcTemplate;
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
    private final AuthService authService;
    private final JdbcTemplate jdbc;

    public OrderService(ServiceOrderMapper orderMapper, UserService userService,
                        AuthService authService, JdbcTemplate jdbc) {
        this.orderMapper = orderMapper;
        this.userService = userService;
        this.authService = authService;
        this.jdbc = jdbc;
    }

    public List<ServiceOrder> list(String status, Long elderUserId) {
        return orderMapper.list(status, elderUserId);
    }

    public ServiceOrder get(Long id) {
        ServiceOrder order = orderMapper.findById(id);
        if (order == null) throw BusinessException.notFound("订单不存在: " + id);
        return order;
    }

    /**
     * 家属为老人下单：默认落在当前登录机构；显式指定其他机构时，必须同时通过
     * 机构状态、老人-家属多机构绑定关系与家属联系人三重校验，才按目标租户写单。
     */
    @Transactional
    public ServiceOrder create(RequestDtos.OrderCreate req) {
        String currentTenant = TenantContext.get();
        String targetTenant = (req.tenantId() == null || req.tenantId().isBlank())
                ? currentTenant : req.tenantId();
        if (!targetTenant.equals(currentTenant)) {
            verifyCrossTenantOrder(targetTenant, req);
        } else {
            userService.requireRole(req.familyUserId(), "FAMILY");
            userService.requireRole(req.elderUserId(), "ELDER");
        }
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
        if (!targetTenant.equals(currentTenant)) {
            TenantContext.set(targetTenant);
            try {
                orderMapper.insert(order);
            } finally {
                TenantContext.set(currentTenant);
            }
        } else {
            orderMapper.insert(order);
        }
        order.setTenantId(targetTenant);
        return order;
    }

    private void verifyCrossTenantOrder(String targetTenant, RequestDtos.OrderCreate req) {
        if (!authService.isTenantActive(targetTenant) || !authService.isDemoTenant(targetTenant)) {
            throw BusinessException.forbidden("越权拒绝：目标机构不存在或已停用");
        }
        List<Map<String, Object>> bindings = jdbc.queryForList("""
                SELECT b.elder_user_id, b.family_user_id
                FROM elder_tenant_binding b
                JOIN sys_user ue ON ue.id = b.elder_user_id AND ue.tenant_id = b.tenant_id AND ue.role = 'ELDER'
                JOIN sys_user uf ON uf.id = b.family_user_id AND uf.tenant_id = b.tenant_id AND uf.role = 'FAMILY'
                WHERE b.tenant_id = ? AND b.elder_user_id = ? AND b.family_user_id = ?
                """, targetTenant, req.elderUserId(), req.familyUserId());
        if (bindings.isEmpty()) {
            // 统一 403，不泄露目标机构是否存在对应档案
            throw BusinessException.forbidden("越权拒绝：该家属未绑定此机构下的这位长辈");
        }
        List<Map<String, Object>> contacts = jdbc.queryForList(
                "SELECT id FROM family_contact WHERE tenant_id = ? AND elder_user_id = ? AND family_user_id = ?",
                targetTenant, req.elderUserId(), req.familyUserId());
        if (contacts.isEmpty()) {
            throw BusinessException.forbidden("越权拒绝：该家属不在目标机构长辈的联系人列表中");
        }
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
