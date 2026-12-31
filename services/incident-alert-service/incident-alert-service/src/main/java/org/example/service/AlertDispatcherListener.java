package org.example.service;

import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.entity.AlertChannelEntity;
import org.example.entity.AlertChannelType;
import org.example.entity.IncidentState;
import org.example.event.IncidentNotificationEvent;
import org.example.repository.AlertChannelRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
@Component
@RequiredArgsConstructor
public class AlertDispatcherListener {

    private static final String LIVE_EVENT_CHANNEL_PREFIX = "workspace:events:";
    private static final int DISCORD_COLOR_RED = 15158332;   // #E74C3C (DOWN)
    private static final int DISCORD_COLOR_GREEN = 3066993;  // #2ECC71 (RESOLVED)

    private final AlertChannelRepository alertChannelRepository;
    private final StringRedisTemplate redisTemplate;
    private final WebhookSigner webhookSigner;
    private final ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private final ExecutorService virtualThreadExecutor = Executors.newVirtualThreadPerTaskExecutor();

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onIncidentNotification(IncidentNotificationEvent event){
        virtualThreadExecutor.submit(() -> dispatchAll(event));
    }

    private void dispatchAll(IncidentNotificationEvent event) {
        try {

            publishLiveUiEvent(event);

            List<AlertChannelEntity> channels = alertChannelRepository.findAllByWorkspaceIdAndEnabledTrue(event.workspaceId());

            if (channels.isEmpty()){
                log.info("No enabled alert channels for workspaceId={}", event.workspaceId());
                return;
            }

            for (AlertChannelEntity channel: channels){
                virtualThreadExecutor.submit(() -> sendToChannel(channel, event));
            }

        } catch (Exception ex) {
            log.error("Unexpected error dispatching alerts for incidentId={}", event.incidentId(), ex);
        }
    }

    private void publishLiveUiEvent(IncidentNotificationEvent event) {
        try {

            String channelName = LIVE_EVENT_CHANNEL_PREFIX + event.workspaceId();
            String eventType = (event.state() == IncidentState.OPEN) ? "INCIDENT_OPENED" : "INCIDENT_RESOLVED";

            Map<String, Object> payload = Map.of(
                    "type", eventType,
                    "incidentId", event.incidentId().toString(),
                    "monitorId", event.monitorId().toString(),
                    "targetUrl", event.targetUrl(),
                    "state", event.state().name(),
                    "rootCause", event.rootCause() != null ? event.rootCause() : "",
                    "occurredAt", event.occurredAt().toString()
            );

            String json = objectMapper.writeValueAsString(payload);
            redisTemplate.convertAndSend(channelName, json);
            log.info("Published live UI event {} to Redis channel {}", eventType, channelName);

        } catch (Exception ex){
            log.error("Failed to publish Redis Pub/Sub live event for incidentId={}", event.incidentId(), ex);
        }
    }

    private void sendToChannel(AlertChannelEntity channel, IncidentNotificationEvent event) {
        try {
            if (channel.getChannelType() == AlertChannelType.DISCORD) {
                sendDiscordAlert(channel, event);
            } else if (channel.getChannelType() == AlertChannelType.WEBHOOK) {
                sendSignedWebhook(channel, event);
            }
        } catch (Exception ex) {
            log.error("Alert delivery failed | channel={} ({}) | incidentId={}",
                    channel.getName(), channel.getChannelType(), event.incidentId(), ex);
        }
    }

    private void sendDiscordAlert(AlertChannelEntity channel, IncidentNotificationEvent event) throws IOException, InterruptedException {

        boolean isOpen = (event.state() == IncidentState.OPEN);
        String title = isOpen ? "🔴 PulseGuard: Monitor DOWN" : "🟢 PulseGuard: Monitor RECOVERED";
        int color = isOpen ? DISCORD_COLOR_RED : DISCORD_COLOR_GREEN;
        String description = isOpen
                ? "An incident has been opened after consecutive probe failures."
                : "The monitor has passed consecutive recovery checks and is back UP.";

        Map<String, Object> embed = Map.of(
                "title", title,
                "description", description,
                "color", color,
                "fields", List.of(
                        Map.of("name", "Target URL", "value", event.targetUrl(), "inline", false),
                        Map.of("name", "Status", "value", event.state().name(), "inline", true),
                        Map.of("name", "Root Cause", "value", event.rootCause() != null ? event.rootCause() : "Recovered", "inline", false),
                        Map.of("name", "Incident ID", "value", event.incidentId().toString(), "inline", false)
                ),
                "timestamp", event.occurredAt().toString()
        );

        Map<String, Object> body = Map.of(
                "username", "PulseGuard Alerts",
                "embeds", List.of(embed)
        );

        String json = objectMapper.writeValueAsString(body);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(channel.getTargetUrl()))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() >= 200 && response.statusCode() < 300) {
            log.info("Discord alert delivered | channel={} | incidentId={}", channel.getName(), event.incidentId());
        } else {
            log.warn("Discord webhook returned HTTP {} | channel={} | body={}",
                    response.statusCode(), channel.getName(), response.body());
        }

    }

    private void sendSignedWebhook(AlertChannelEntity channel, IncidentNotificationEvent event) throws IOException, InterruptedException{
        String eventType = (event.state() == IncidentState.OPEN)
                ? "incident.opened"
                : "incident.resolved";

        Map<String, Object> payload = Map.of(
                "event", eventType,
                "incidentId", event.incidentId().toString(),
                "monitorId", event.monitorId().toString(),
                "workspaceId", event.workspaceId().toString(),
                "targetUrl", event.targetUrl(),
                "state", event.state().name(),
                "rootCause", event.rootCause() != null ? event.rootCause() : "",
                "occurredAt", event.occurredAt().toString()
        );

        String json = objectMapper.writeValueAsString(payload);
        long timestamp = Instant.now().getEpochSecond();

        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                .uri(URI.create(channel.getTargetUrl()))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .header("User-Agent", "PulseGuard-Webhook/1.0")
                .header("X-PulseGuard-Event", eventType)
                .header("X-PulseGuard-Timestamp", String.valueOf(timestamp))
                .POST(HttpRequest.BodyPublishers.ofString(json));

        if (channel.getSecret() != null && !channel.getSecret().isBlank()) {
            String signature = webhookSigner.sign(channel.getSecret(), timestamp, json);
            reqBuilder.header("X-PulseGuard-Signature", signature);
        }

        HttpResponse<String> response = httpClient.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() >= 200 && response.statusCode() < 300) {
            log.info("Signed webhook delivered | channel={} | status={} | incidentId={}",
                    channel.getName(), response.statusCode(), event.incidentId());
        } else {
            log.warn("Webhook endpoint returned HTTP {} | channel={}", response.statusCode(), channel.getName());
        }
    }


    @PreDestroy
    public void shutdown(){
        virtualThreadExecutor.close();
    }


}
