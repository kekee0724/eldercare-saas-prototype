package com.eldercare.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.dto.RequestDtos;
import com.eldercare.entity.IotDevice;
import com.eldercare.service.IotService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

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

    /** 上报幂等：带 requestId 时同键同摘要重放无副作用，同键异摘要建异常工单。 */
    @PostMapping("/readings")
    public ApiResponse<IotService.ReadingResult> report(@Valid @RequestBody RequestDtos.IotReading req) {
        return ApiResponse.ok(iotService.reportReading(req));
    }

    @GetMapping("/exception-tickets")
    public ApiResponse<List<IotService.ExceptionTicket>> exceptionTickets(
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(iotService.listExceptionTickets(status));
    }

    @PostMapping("/exception-tickets/{id}/resolve")
    public ApiResponse<IotService.ExceptionTicket> resolveTicket(
            @PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        return ApiResponse.ok(iotService.resolveExceptionTicket(id,
                body == null ? null : body.get("resolution")));
    }
}
