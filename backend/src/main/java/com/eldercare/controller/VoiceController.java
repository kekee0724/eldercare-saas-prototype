package com.eldercare.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.dto.RequestDtos;
import com.eldercare.service.VoiceIntentService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/voice")
public class VoiceController {
    private final VoiceIntentService voiceIntentService;

    public VoiceController(VoiceIntentService voiceIntentService) {
        this.voiceIntentService = voiceIntentService;
    }

    @PostMapping("/query")
    public ApiResponse<VoiceIntentService.VoiceQueryResponse> query(
            @Valid @RequestBody RequestDtos.VoiceQuery req) {
        return ApiResponse.ok(voiceIntentService.query(req.text(), req.elderUserId(), req.mode()));
    }
}
