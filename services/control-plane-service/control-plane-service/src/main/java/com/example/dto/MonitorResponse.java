package com.example.dto;

import com.example.entity.HttpMethodType;
import com.example.entity.Monitor;
import com.example.entity.MonitorStatus;

import java.time.Instant;
import java.util.UUID;

public record MonitorResponse(
        UUID id,
        UUID workspaceId,
        String name,
        String targetUrl,
        HttpMethodType httpMethod,
        Integer intervalSeconds,
        Integer timeoutMs,
        Integer expectedStatus,
        Integer failureThreshold,
        Integer recoveryThreshold,
        MonitorStatus status,
        Boolean isPublic,
        Instant createdAt,
        Instant updatedAt
) {
    public static MonitorResponse from(Monitor m) {
        return new MonitorResponse(
                m.getId(),
                m.getWorkspace().getId(),
                m.getName(),
                m.getTargetUrl(),
                m.getHttpMethod(),
                m.getIntervalSeconds(),
                m.getTimeoutMs(),
                m.getExpectedStatus(),
                m.getFailureThreshold(),
                m.getRecoveryThreshold(),
                m.getStatus(),
                m.getIsPublic(),
                m.getCreatedAt(),
                m.getUpdatedAt()
        );
    }
}
