package com.example.dto;

import java.util.UUID;

public record MonitorScheduleConfig(
        UUID monitorId,
        UUID workspaceId,
        String targetUrl,
        String httpMethod,
        Integer intervalSeconds,
        Integer timeoutMs,
        Integer expectedStatus,
        Integer failureThreshold,
        Integer recoveryThreshold
) { }
