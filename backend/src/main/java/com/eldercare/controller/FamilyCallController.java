package com.eldercare.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.dto.RequestDtos;
import com.eldercare.service.FamilyCallService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** 安伴亲情通话：多位演示家属列表、防误触确认后的演示通话记录（RTC 未接通）。 */
@RestController
@RequestMapping("/api/family")
public class FamilyCallController {
    private final FamilyCallService familyCallService;

    public FamilyCallController(FamilyCallService familyCallService) {
        this.familyCallService = familyCallService;
    }

    @GetMapping("/contacts")
    public ApiResponse<Map<String, Object>> contacts(@RequestParam(required = false) Long elderUserId) {
        return ApiResponse.ok(familyCallService.contacts(elderUserId));
    }

    @PostMapping("/calls")
    public ApiResponse<Map<String, Object>> placeCall(@Valid @RequestBody RequestDtos.FamilyCallCreate req) {
        return ApiResponse.ok(familyCallService.placeDemoCall(req));
    }

    @GetMapping("/calls")
    public ApiResponse<Map<String, Object>> calls(@RequestParam(required = false) Long elderUserId,
                                                  @RequestParam(defaultValue = "10") int limit) {
        return ApiResponse.ok(familyCallService.callRecords(elderUserId, limit));
    }
}
