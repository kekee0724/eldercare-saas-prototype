package com.eldercare.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.dto.RequestDtos;
import com.eldercare.entity.Appointment;
import com.eldercare.service.AppointmentService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/appointments")
public class AppointmentController {
    private final AppointmentService appointmentService;

    public AppointmentController(AppointmentService appointmentService) {
        this.appointmentService = appointmentService;
    }

    @GetMapping
    public ApiResponse<List<Appointment>> list(@RequestParam(required = false) Long elderUserId) {
        return ApiResponse.ok(appointmentService.list(elderUserId));
    }

    @PostMapping
    public ApiResponse<Appointment> create(@Valid @RequestBody RequestDtos.AppointmentCreate req) {
        return ApiResponse.ok(appointmentService.create(req));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> cancel(@PathVariable Long id) {
        appointmentService.cancel(id);
        return ApiResponse.ok(null);
    }
}
