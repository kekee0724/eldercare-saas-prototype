package com.eldercare.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.common.BusinessException;
import com.eldercare.entity.Notification;
import com.eldercare.mapper.NotificationMapper;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationMapper notificationMapper;

    public NotificationController(NotificationMapper notificationMapper) {
        this.notificationMapper = notificationMapper;
    }

    @GetMapping
    public ApiResponse<List<Notification>> list(@RequestParam(required = false) Long familyUserId,
                                                @RequestParam(required = false, defaultValue = "50") Integer limit) {
        int safeLimit = Math.min(Math.max(limit == null ? 50 : limit, 1), 200);
        return ApiResponse.ok(notificationMapper.list(familyUserId, safeLimit));
    }

    @PostMapping("/{id}/read")
    public ApiResponse<Void> markRead(@PathVariable Long id, @RequestParam Long familyUserId) {
        if (notificationMapper.markRead(id, familyUserId) == 0) {
            throw BusinessException.notFound("通知不存在或不属于该家属");
        }
        return ApiResponse.ok(null);
    }
}
