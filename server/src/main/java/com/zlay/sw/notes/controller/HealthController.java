package com.zlay.sw.notes.controller;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 健康检查接口，用于 M0 阶段验证四端与后端连通性。
 * 按规格书 6.2：GET /api/health 免鉴权，返回 {status:"ok", version:"..."}。
 */
@RestController
@RequestMapping("/api")
public class HealthController {

    /** 应用版本，来自环境变量 APP_VERSION，便于部署后确认运行的是哪一版。 */
    private final String appVersion;

    /**
     * 构造控制器并注入版本号。
     *
     * @param appVersion 版本号字符串
     */
    public HealthController(@Value("${app.version:0.1.0-m0}") String appVersion) {
        this.appVersion = appVersion;
    }

    /**
     * 返回服务健康状态与版本号。
     *
     * @return 包含 status 与 version 的 JSON 对象
     */
    @GetMapping("/health")
    public Map<String, String> health() {
        Map<String, String> result = new LinkedHashMap<>();
        result.put("status", "ok");
        result.put("version", appVersion);
        return result;
    }
}
