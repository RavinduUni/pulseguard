package com.example.dto;

import java.util.UUID;

public record AuthResponse(
        String accessToken,
        String tokenType,
        UUID userId,
        UUID workspaceId,
        String workspaceSlug,
        String email
) { }
