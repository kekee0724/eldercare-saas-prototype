package com.eldercare.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.dto.RequestDtos;
import com.eldercare.entity.CareTask;
import com.eldercare.service.CareTaskService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/care-tasks")
public class CareTaskController {
    private final CareTaskService careTaskService;

    public CareTaskController(CareTaskService careTaskService) {
        this.careTaskService = careTaskService;
    }

    @GetMapping
    public ApiResponse<List<CareTask>> list(@RequestParam(required = false) Long caregiverUserId,
                                            @RequestParam(required = false) String status) {
        return ApiResponse.ok(careTaskService.list(caregiverUserId, status));
    }

    @GetMapping("/{id}")
    public ApiResponse<CareTask> get(@PathVariable Long id) {
        return ApiResponse.ok(careTaskService.get(id));
    }

    @PostMapping("/{id}/accept")
    public ApiResponse<CareTask> accept(@PathVariable Long id,
                                        @RequestParam(required = false) Long caregiverUserId) {
        return ApiResponse.ok(careTaskService.accept(id, caregiverUserId));
    }

    @PostMapping("/{id}/record")
    public ApiResponse<CareTask> submitRecord(@PathVariable Long id,
                                              @RequestParam(required = false) Long caregiverUserId,
                                              @Valid @RequestBody RequestDtos.TaskRecordSubmit req) {
        return ApiResponse.ok(careTaskService.submitRecord(id, caregiverUserId, req));
    }
}
