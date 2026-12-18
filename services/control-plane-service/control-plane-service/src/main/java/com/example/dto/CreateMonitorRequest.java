package com.example.dto;

import com.example.entity.HttpMethodType;
import jakarta.validation.constraints.*;

public record CreateMonitorRequest(
        @NotBlank(message = "Monitor name is required")
        @Size(max = 150)
        String name,

        @NotBlank(message = "Target URL is required")
        @Pattern(regexp = "^https?://.*", message = "URL must start with http:// or https://")
        String targetUrl,

        HttpMethodType httpMethod,

        @Min(value = 15, message = "Minimum check interval is 15 seconds")
        @Max(value = 3600, message = "Maximum check interval is 3600 seconds")
        Integer intervalSeconds,

        @Min(1000) @Max(30000)
        Integer timeoutMs,

        @Min(100) @Max(599)
        Integer expectedStatus,

        @Min(1) @Max(10)
        Integer failureThreshold,

        @Min(1) @Max(10)
        Integer recoveryThreshold,

        Boolean isPublic
) {}
