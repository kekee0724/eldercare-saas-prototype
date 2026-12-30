package com.eldercare.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.dto.RequestDtos;
import com.eldercare.entity.IotDevice;
import com.eldercare.service.IotService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/iot")
public class IotController {
    private final IotService iotService;

    public IotController(IotService iotService) {
        this.iotService = iotService;
    }

    @PostMapping("/heartbeat")
    public ApiResponse<IotDevice> heartbeat(@Valid @RequestBody RequestDtos.IotHeartbeat req) {
        return ApiResponse.ok(iotService.heartbeat(req));
    }

    @GetMapping("/devices")
    public ApiResponse<List<IotDevice>> devices() {
        return ApiResponse.ok(iotService.listDevices());
    }

    @PostMapping("/readings")
    public ApiResponse<IotService.ReadingResult> report(@Valid @RequestBody RequestDtos.IotReading req) {
        return ApiResponse.ok(iotService.reportReading(req));
    }
}
