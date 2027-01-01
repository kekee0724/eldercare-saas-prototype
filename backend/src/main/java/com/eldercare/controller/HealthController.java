package com.eldercare.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.dto.RequestDtos;
import com.eldercare.entity.HealthRecord;
import com.eldercare.security.AuthService;
import com.eldercare.security.Principal;
import com.eldercare.security.SecurityContext;
import com.eldercare.service.HealthService;
import com.eldercare.service.AiHealthReportService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/health")
public class HealthController {
    private final HealthService healthService;
    private final AuthService authService;
    private final AiHealthReportService aiHealthReportService;

    public HealthController(HealthService healthService, AuthService authService,
                            AiHealthReportService aiHealthReportService) {
        this.healthService = healthService;
        this.authService = authService;
        this.aiHealthReportService = aiHealthReportService;
    }

    /** AI 健康报告：只读统计量生成，数字校验，降级模板标注来源，家属可见。 */
    @GetMapping("/elder/{elderId}/ai-report")
    public ApiResponse<AiHealthReportService.AiReport> aiReport(
            @PathVariable Long elderId, @RequestParam(required = false) Integer days) {
        return ApiResponse.ok(aiHealthReportService.report(boundElderId(elderId), days));
    }

    /** 老人本人身份只读本人绑定档案，忽略客户端传入的其他 elderUserId；租户隔离由鉴权与 MyBatis-Plus 保证。 */
    private Long boundElderId(Long requested) {
        Principal p = SecurityContext.get();
        if (p != null && "ELDER".equals(p.role())) {
            Object bound = authService.elderProfileFor(p.tenantId()).get("elderUserId");
            if (bound != null) return ((Number) bound).longValue();
        }
        return requested;
    }

    @GetMapping("/records")
    public ApiResponse<List<HealthRecord>> list(@RequestParam(defaultValue = "1") Long elderUserId,
                                                @RequestParam(required = false) String recordType,
                                                @RequestParam(required = false) Integer limit) {
        return ApiResponse.ok(healthService.list(boundElderId(elderUserId), recordType, limit));
    }

    @PostMapping("/records")
    public ApiResponse<HealthRecord> submit(@Valid @RequestBody RequestDtos.HealthRecordCreate req) {
        return ApiResponse.ok(healthService.submit(req));
    }

    @GetMapping("/elder/{elderId}/latest-blood-pressure")
    public ResponseEntity<ApiResponse<HealthRecord>> latestBloodPressure(@PathVariable Long elderId) {
        HealthRecord record = healthService.latestBloodPressure(boundElderId(elderId));
        if (record == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.fail(404, "该老人暂无血压记录"));
        }
        return ResponseEntity.ok(ApiResponse.ok(record));
    }

    /** 按指标读取最新值缓存/数据库，供安伴健康、H5 健康档案与语音助手共享同一数据源。 */
    @GetMapping("/elder/{elderId}/latest")
    public ResponseEntity<ApiResponse<HealthRecord>> latestOf(@PathVariable Long elderId,
                                                              @RequestParam String recordType) {
        HealthRecord record = healthService.latestOf(boundElderId(elderId), recordType);
        if (record == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.fail(404, "该老人暂无该指标记录"));
        }
        return ResponseEntity.ok(ApiResponse.ok(record));
    }
}
