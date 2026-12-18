package com.example.dto;

import com.example.entity.MonitorStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateMonitorRequest(
        @Size(max = 150)
        String name,

        @Pattern(regexp = "^https?://.*", message = "URL must start with http:// or https://")
        String targetUrl,

        @Min(15) @Max(3600)
        Integer intervalSeconds,

        @Min(1000) @Max(30000)
        Integer timeoutMs,

        @Min(100) @Max(599)
        Integer expectedStatus,

        @Min(1) @Max(10)
        Integer failureThreshold,

        MonitorStatus status,  // PAUSED හෝ ACTIVE කිරීමට

        Boolean isPublic
) {}
