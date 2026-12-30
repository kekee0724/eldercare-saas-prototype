package com.eldercare.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.dto.RequestDtos;
import com.eldercare.security.AuthService;
import com.eldercare.security.Principal;
import com.eldercare.security.SecurityContext;
import com.eldercare.service.VoiceAsrService;
import com.eldercare.service.VoiceIntentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/voice")
public class VoiceController {
    private static final long MAX_AUDIO_BYTES = 10L * 1024 * 1024;
    public static final String ASR_UNAVAILABLE_MESSAGE = "当前设备不支持语音识别，可打字输入";

    private final VoiceIntentService voiceIntentService;
    private final VoiceAsrService voiceAsrService;
    private final AuthService authService;

    public VoiceController(VoiceIntentService voiceIntentService, VoiceAsrService voiceAsrService,
                           AuthService authService) {
        this.voiceIntentService = voiceIntentService;
        this.voiceAsrService = voiceAsrService;
        this.authService = authService;
    }

    /** 老人本人身份语音只查绑定老人档案，忽略客户端指定的其他老人编号。 */
    private Long boundElderId(Long requested) {
        Principal p = SecurityContext.get();
        if (p != null && "ELDER".equals(p.role())) {
            Object bound = authService.elderProfileFor(p.tenantId()).get("elderUserId");
            if (bound != null) return ((Number) bound).longValue();
        }
        return requested;
    }

    public record VoiceResponseData(
            boolean asrAvailable,
            String transcript,
            String message
    ) {}

    @PostMapping("/query")
    public ApiResponse<VoiceIntentService.VoiceQueryResponse> query(
            @Valid @RequestBody RequestDtos.VoiceQuery req) {
        return ApiResponse.ok(voiceIntentService.query(req.text(), boundElderId(req.elderUserId()), req.mode()));
    }

    /**
     * 录音上传接口骨架：鉴权由 AuthFilter 统一处理（需 Bearer token）。
     * 未配置外部 ASR 服务时诚实返回 asrAvailable=false，不落盘音频、不伪造识别文本。
     */
    @PostMapping(value = "/asr", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<VoiceResponseData>> asr(
            @RequestPart(value = "audio", required = false) MultipartFile audio,
            @RequestParam(value = "elderUserId", required = false) Long elderUserId) {
        if (audio == null || audio.isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.fail(400, "录音文件为空，请重新录音"));
        }
        if (audio.getSize() > MAX_AUDIO_BYTES) {
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                    .body(ApiResponse.fail(413, "录音文件过大，最长 30 秒"));
        }
        if (!voiceAsrService.isAvailable()) {
            return ResponseEntity.ok(ApiResponse.ok(
                    new VoiceResponseData(false, null, ASR_UNAVAILABLE_MESSAGE)));
        }
        String transcript;
        try {
            transcript = voiceAsrService.transcribe(audio.getBytes(), audio.getContentType());
        } catch (java.io.IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ApiResponse.fail(500, "录音读取失败，请重试或打字输入"));
        }
        if (transcript == null || transcript.isBlank()) {
            return ResponseEntity.ok(ApiResponse.ok(
                    new VoiceResponseData(true, null, "没听清楚，请再说一次，或用下方文字查询")));
        }
        return ResponseEntity.ok(ApiResponse.ok(
                new VoiceResponseData(true, transcript, "识别完成")));
    }
}
