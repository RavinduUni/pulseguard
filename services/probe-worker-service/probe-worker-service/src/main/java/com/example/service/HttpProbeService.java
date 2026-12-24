package com.example.service;

import com.example.dto.MonitorScheduleConfig;
import com.example.dto.ProbeResult;
import org.springframework.stereotype.Service;

import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
public class HttpProbeService {

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public ProbeResult probe(MonitorScheduleConfig config){
        long startNanos = System.nanoTime();
        Instant checkedAt = Instant.now();

        try {

            String method = config.httpMethod() != null ? config.httpMethod() : "GET";
            int timeoutMs = config.timeoutMs() != null ? config.timeoutMs() : 5000;
            int expectedStatus = config.expectedStatus()  != null ? config.expectedStatus() : 200;

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(config.targetUrl()))
                    .timeout(Duration.ofMillis(timeoutMs))
                    .header("User-Agent", "PulseGuard-Monitor/1.0")
                    .method(method, HttpRequest.BodyPublishers.noBody())
                    .build();

            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());

            long latencyMs = (System.nanoTime() - startNanos) / 1_000_000;
            int statusCode = response.statusCode();
            boolean success = (statusCode == expectedStatus);

            String errorType = success ? null : "UNEXPECTED_STATUS";
            String errorMessage = success ? null
                    : "Expected HTTP " + expectedStatus + " but received " + statusCode;

            return new ProbeResult(
                    UUID.randomUUID(),
                    config.monitorId(),
                    config.workspaceId(),
                    config.targetUrl(),
                    success,
                    statusCode,
                    latencyMs,
                    errorType,
                    errorMessage,
                    checkedAt
            );

        } catch (HttpTimeoutException ex) {
            return failureResult(config, startNanos, checkedAt, "TIMEOUT", "Request timed out after " + config.timeoutMs() + "ms");
        } catch (ConnectException ex) {
            return failureResult(config, startNanos, checkedAt, "CONNECTION_REFUSED", "Could not connect to target host");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return failureResult(config, startNanos, checkedAt, "INTERRUPTED", "Probe was interrupted");
        } catch (Exception ex) {
            return failureResult(config, startNanos, checkedAt, "NETWORK_ERROR", ex.getMessage());
        }
    }

    private ProbeResult failureResult(MonitorScheduleConfig config, long startNanos, Instant checkedAt,
                                      String errorType, String errorMessage) {
        long latencyMs = (System.nanoTime() - startNanos) / 1_000_000;
        return new ProbeResult(
                UUID.randomUUID(),
                config.monitorId(),
                config.workspaceId(),
                config.targetUrl(),
                false,
                null,
                latencyMs,
                errorType,
                errorMessage,
                checkedAt
        );
    }
}
