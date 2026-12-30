package com.eldercare.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.dto.RequestDtos;
import com.eldercare.entity.ServiceOrder;
import com.eldercare.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    public ApiResponse<List<ServiceOrder>> list(@RequestParam(required = false) String status,
                                                @RequestParam(required = false) Long elderUserId) {
        return ApiResponse.ok(orderService.list(status, elderUserId));
    }

    @GetMapping("/{id}")
    public ApiResponse<ServiceOrder> get(@PathVariable Long id) {
        return ApiResponse.ok(orderService.get(id));
    }

    @PostMapping
    public ApiResponse<ServiceOrder> create(@Valid @RequestBody RequestDtos.OrderCreate req) {
        return ApiResponse.ok(orderService.create(req));
    }

    @PostMapping("/{id}/status")
    public ApiResponse<ServiceOrder> transition(@PathVariable Long id,
                                                @Valid @RequestBody RequestDtos.OrderStatusUpdate req) {
        return ApiResponse.ok(orderService.transition(id, req));
    }
}
