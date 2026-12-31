package org.example.event;

import org.example.entity.IncidentState;

import java.time.Instant;
import java.util.UUID;

public record IncidentNotificationEvent(
        UUID incidentId,
        UUID monitorId,
        UUID workspaceId,
        String targetUrl,
        IncidentState state,
        String rootCause,
        Instant occurredAt
) {
}
