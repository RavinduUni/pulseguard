package com.example.service;

import com.example.dto.MonitorScheduleConfig;
import com.example.dto.ProbeResult;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProbeScheduler {

    private final MonitorQueueService queueService;
    private final HttpProbeService httpProbeService;
    private final ProbeResultPublisher resultPublisher;

    private final ExecutorService virtualThreadExecutor = Executors.newVirtualThreadPerTaskExecutor();

    @Scheduled(fixedDelayString = "${worker.poll-interval-ms:2000}")
    public void pollAndProbe() {
        List<String> dueMonitorIds = queueService.claimDueMonitors();
        if (dueMonitorIds.isEmpty()) {
            return;
        }

        log.debug("Claimed {} due monitor(s) from Redis", dueMonitorIds.size());

        for (String monitorId : dueMonitorIds) {
            virtualThreadExecutor.submit(() -> executeProbe(monitorId));
        }
    }

    private void executeProbe(String monitorId) {
        try {
            Optional<MonitorScheduleConfig> configOpt = queueService.getMonitorConfig(monitorId);

            if (configOpt.isEmpty()) {
                queueService.removeFromQueue(monitorId);
                return;
            }

            MonitorScheduleConfig config = configOpt.get();
            ProbeResult result = httpProbeService.probe(config);

            if (result.success()) {
                log.info("[UP]   url={} | status={} | latency={}ms | monitorId={}",
                        result.targetUrl(), result.statusCode(), result.latencyMs(), result.monitorId());
            } else {
                log.warn("[DOWN] url={} | status={} | latency={}ms | error={} ({}) | monitorId={}",
                        result.targetUrl(), result.statusCode(), result.latencyMs(),
                        result.errorType(), result.errorMessage(), result.monitorId());
            }

            // Step 4 දී මෙතනින් result එක AWS SQS queue එකට publish කරනවා!
            resultPublisher.publish(result);

            // ඊළඟ check වෙලාවට ආපහු Redis monitors:due එකට දානවා
            int interval = config.intervalSeconds() != null ? config.intervalSeconds() : 60;
            queueService.reschedule(monitorId, interval);
        } catch (Exception ex) {
            log.error("Unexpected error while probing monitor {}", monitorId, ex);
        }
    }

    @PreDestroy
    public void shutdown() {
        virtualThreadExecutor.close();
    }
}
