package com.example.dto;

import com.example.entity.HttpMethodType;
import com.example.entity.Monitor;

import java.util.UUID;

public record MonitorScheduleConfig(
        UUID monitorId,
        UUID workspaceId,
        String targetUrl,
        HttpMethodType httpMethod,
        Integer intervalSeconds,
        Integer timeoutMs,
        Integer expectedStatus,
        Integer failureThreshold,
        Integer recoveryThreshold
) {
    public static MonitorScheduleConfig from(Monitor m) {
        return new MonitorScheduleConfig(
                m.getId(),
                m.getWorkspace().getId(),
                m.getTargetUrl(),
                m.getHttpMethod(),
                m.getIntervalSeconds(),
                m.getTimeoutMs(),
                m.getExpectedStatus(),
                m.getFailureThreshold(),
                m.getRecoveryThreshold()
        );
    }
}
