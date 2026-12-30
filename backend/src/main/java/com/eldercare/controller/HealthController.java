package com.eldercare.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.dto.RequestDtos;
import com.eldercare.entity.HealthRecord;
import com.eldercare.service.HealthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/health")
public class HealthController {
    private final HealthService healthService;

    public HealthController(HealthService healthService) {
        this.healthService = healthService;
    }

    @GetMapping("/records")
    public ApiResponse<List<HealthRecord>> list(@RequestParam(defaultValue = "1") Long elderUserId,
                                                @RequestParam(required = false) String recordType,
                                                @RequestParam(required = false) Integer limit) {
        return ApiResponse.ok(healthService.list(elderUserId, recordType, limit));
    }

    @PostMapping("/records")
    public ApiResponse<HealthRecord> submit(@Valid @RequestBody RequestDtos.HealthRecordCreate req) {
        return ApiResponse.ok(healthService.submit(req));
    }

    @GetMapping("/elder/{elderId}/latest-blood-pressure")
    public ResponseEntity<ApiResponse<HealthRecord>> latestBloodPressure(@PathVariable Long elderId) {
        HealthRecord record = healthService.latestBloodPressure(elderId);
        if (record == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.fail(404, "该老人暂无血压记录"));
        }
        return ResponseEntity.ok(ApiResponse.ok(record));
    }
}
