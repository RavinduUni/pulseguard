package org.example.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.dto.ProbeResultEvent;
import org.example.entity.IncidentEntity;
import org.example.entity.IncidentState;
import org.example.entity.ProbeResultEntity;
import org.example.event.IncidentNotificationEvent;
import org.example.repository.IncidentRepository;
import org.example.repository.ProbeResultRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class IncidentEvaluationService {
    private static final String IDEM_PREFIX = "idem:probe:";
    private static final String FAIL_STREAK_PREFIX = "monitor:streak:fail:";
    private static final String PASS_STREAK_PREFIX = "monitor:streak:pass:";
    private static final String CONFIG_PREFIX = "monitor:cfg:";

    private static final List<IncidentState> ACTIVE_STATES = List.of(IncidentState.OPEN, IncidentState.ACKNOWLEDGED);

    private final ProbeResultRepository probeResultRepository;
    private final IncidentRepository incidentRepository;
    private final StringRedisTemplate redisTemplate;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;


    @Transactional
    public void processEvent(ProbeResultEvent event) {
        String idemKey = IDEM_PREFIX + event.eventId();

        // 1. Idempotency check (Redis fast-path + DB authoritative check)
        if (Boolean.TRUE.equals(redisTemplate.hasKey(idemKey)) || probeResultRepository.existsByEventId(event.eventId())) {
            log.debug("Skipping duplicate ProbeResult eventId={}", event.eventId());
            return;
        }

        // 2. Save probe result history to PostgreSQL
        ProbeResultEntity savedResult = ProbeResultEntity.builder()
                .eventId(event.eventId())
                .monitorId(event.monitorId())
                .workspaceId(event.workspaceId())
                .targetUrl(event.targetUrl())
                .success(event.success())
                .statusCode(event.statusCode())
                .latencyMs(event.latencyMs())
                .errorType(event.errorType())
                .errorMessage(event.errorMessage())
                .checkedAt(event.checkedAt())
                .build();
        probeResultRepository.save(savedResult);

        // 3. Anti-flapping evaluation
        Thresholds thresholds = readThresholdsFromRedis(event.monitorId());
        if (event.success()) {
            handleSuccess(event, thresholds.recoveryThreshold());
        } else {
            handleFailure(event, thresholds.failureThreshold());
        }

        // 4. Mark eventId as processed in Redis (15 min TTL)
        redisTemplate.opsForValue().set(idemKey, "1", Duration.ofMinutes(15));
    }

    private void handleFailure(ProbeResultEvent event, int failureThreshold) {
        String monitorIdStr = event.monitorId().toString();
        String failKey = FAIL_STREAK_PREFIX + monitorIdStr;
        String passKey = PASS_STREAK_PREFIX + monitorIdStr;

        // Fail වුණු ගමන් pass streak එක reset කරනවා
        redisTemplate.delete(passKey);
        Long consecutiveFailures = redisTemplate.opsForValue().increment(failKey);
        redisTemplate.expire(failKey, Duration.ofHours(1));

        long failCount = consecutiveFailures != null ? consecutiveFailures : 1L;
        log.info("Monitor {} failure streak: {}/{}", monitorIdStr, failCount, failureThreshold);

        if (failCount < failureThreshold) {
            return; // තාම threshold එකට ආවේ නෑ — alert යවන්නේ නෑ (Anti-flapping)
        }

        Optional<IncidentEntity> existingActive =
                incidentRepository.findFirstByMonitorIdAndStateIn(event.monitorId(), ACTIVE_STATES);

        if (existingActive.isPresent()) {
            return; // දැනටමත් OPEN incident එකක් තියෙනවා
        }

        String rootCause = String.format("%d consecutive failures (%s: %s)",
                failCount,
                event.errorType() != null ? event.errorType() : "HTTP_" + event.statusCode(),
                event.errorMessage() != null ? event.errorMessage() : "Target unreachable");

        IncidentEntity incident = incidentRepository.save(IncidentEntity.builder()
                .monitorId(event.monitorId())
                .workspaceId(event.workspaceId())
                .state(IncidentState.OPEN)
                .rootCause(rootCause)
                .startedAt(event.checkedAt())
                .build());

        updateMonitorStatus(event.monitorId(), "DOWN");

        log.error("[INCIDENT OPENED] incidentId={} | monitorId={} | url={} | cause={}",
                incident.getId(), event.monitorId(), event.targetUrl(), rootCause);

        // Step 5B දී මෙතනින් Discord / Signed Webhook alert එක යවනවා!
        eventPublisher.publishEvent(new IncidentNotificationEvent(
                incident.getId(),
                event.monitorId(),
                event.workspaceId(),
                event.targetUrl(),
                IncidentState.OPEN,
                rootCause,
                event.checkedAt()
        ));
    }

    private void handleSuccess(ProbeResultEvent event, int recoveryThreshold) {
        String monitorIdStr = event.monitorId().toString();
        String failKey = FAIL_STREAK_PREFIX + monitorIdStr;
        String passKey = PASS_STREAK_PREFIX + monitorIdStr;

        // Pass වුණු ගමන් fail streak එක reset කරනවා
        redisTemplate.delete(failKey);

        Optional<IncidentEntity> existingActive =
                incidentRepository.findFirstByMonitorIdAndStateIn(event.monitorId(), ACTIVE_STATES);

        if (existingActive.isEmpty()) {
            // අලුතින් හදපු ACTIVE monitor එකක් පළවෙනි පාර pass වුණාම UP කරනවා
            jdbcTemplate.update(
                    "UPDATE monitors SET status = 'UP', updated_at = NOW() WHERE id = ? AND status = 'ACTIVE'",
                    event.monitorId()
            );
            return;
        }

        Long consecutivePasses = redisTemplate.opsForValue().increment(passKey);
        redisTemplate.expire(passKey, Duration.ofHours(1));

        long passCount = consecutivePasses != null ? consecutivePasses : 1L;
        log.info("Monitor {} recovery streak: {}/{}", monitorIdStr, passCount, recoveryThreshold);

        if (passCount < recoveryThreshold) {
            return;
        }

        IncidentEntity incident = existingActive.get();
        incident.setState(IncidentState.RESOLVED);
        incident.setResolvedAt(event.checkedAt());
        incidentRepository.save(incident);

        redisTemplate.delete(passKey);
        updateMonitorStatus(event.monitorId(), "UP");

        log.info("[INCIDENT RESOLVED] incidentId={} | monitorId={} | url={}",
                incident.getId(), event.monitorId(), event.targetUrl());

        // Step 5B දී මෙතනින් Recovery alert එක යවනවා!
        eventPublisher.publishEvent(new IncidentNotificationEvent(
                incident.getId(),
                event.monitorId(),
                event.workspaceId(),
                event.targetUrl(),
                IncidentState.RESOLVED,
                incident.getRootCause(),
                event.checkedAt()
        ));

    }

    private void updateMonitorStatus(UUID monitorId, String newStatus) {
        // PAUSED කරපු monitor එකක status එක overwrite කරන්නේ නෑ
        jdbcTemplate.update(
                "UPDATE monitors SET status = ?, updated_at = NOW() WHERE id = ? AND status <> 'PAUSED'",
                newStatus, monitorId
        );
    }

    private Thresholds readThresholdsFromRedis(UUID monitorId) {
        try {
            String json = redisTemplate.opsForValue().get(CONFIG_PREFIX + monitorId);
            if (json != null) {
                JsonNode node = objectMapper.readTree(json);
                int fail = node.path("failureThreshold").asInt(3);
                int recover = node.path("recoveryThreshold").asInt(2);
                return new Thresholds(fail, recover);
            }
        } catch (Exception ex) {
            log.warn("Could not read thresholds from Redis for monitor {}, using defaults", monitorId);
        }
        return new Thresholds(3, 2);
    }

    private record Thresholds(int failureThreshold, int recoveryThreshold) {}
}
