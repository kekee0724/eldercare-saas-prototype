package com.eldercare.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.service.AppVersionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** 公开只读版本公告：供四 App 启动更新检查、关于页手动检查与下载页同数据源展示。 */
@RestController
@RequestMapping("/api/app-versions")
public class AppVersionController {
    private final AppVersionService service;

    public AppVersionController(AppVersionService service) {
        this.service = service;
    }

    @GetMapping("/{appKey}/latest")
    public ApiResponse<Map<String, Object>> latest(@PathVariable String appKey,
                                                   @RequestParam(required = false) String currentVersion,
                                                   @RequestParam(required = false) Integer currentVersionCode) {
        return ApiResponse.ok(service.latest(appKey, currentVersion, currentVersionCode));
    }

    @GetMapping("/{appKey}/history")
    public ApiResponse<List<Map<String, Object>>> history(@PathVariable String appKey) {
        return ApiResponse.ok(service.history(appKey));
    }
}
