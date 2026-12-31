package org.example.dto;

import java.time.Instant;
import java.util.UUID;

public record ProbeResultEvent(
        UUID eventId,
        UUID monitorId,
        UUID workspaceId,
        String targetUrl,
        boolean success,
        Integer statusCode,
        long latencyMs,
        String errorType,
        String errorMessage,
        Instant checkedAt
) { }
