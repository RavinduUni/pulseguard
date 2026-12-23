package com.example.service;

import com.example.dto.CreateMonitorRequest;
import com.example.dto.MonitorResponse;
import com.example.dto.MonitorScheduleConfig;
import com.example.dto.UpdateMonitorRequest;
import com.example.entity.HttpMethodType;
import com.example.entity.Monitor;
import com.example.entity.MonitorStatus;
import com.example.entity.Workspace;
import com.example.event.MonitorScheduleEvent;
import com.example.exception.ResourceNotFoundException;
import com.example.repository.MonitorRepository;
import com.example.repository.WorkspaceRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class MonitorService {
    private final MonitorRepository monitorRepository;
    private final WorkspaceRepository workspaceRepository;
    private final ApplicationEventPublisher eventPublisher;

    public MonitorService(MonitorRepository monitorRepository, WorkspaceRepository workspaceRepository, ApplicationEventPublisher eventPublisher) {
        this.monitorRepository = monitorRepository;
        this.workspaceRepository = workspaceRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public MonitorResponse createMonitor(UUID workspaceId, CreateMonitorRequest req) {
        Workspace workspace = workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> new ResourceNotFoundException("Workspace not found: " + workspaceId));

        Monitor monitor = Monitor.builder()
                .workspace(workspace)
                .name(req.name())
                .targetUrl(req.targetUrl())
                .httpMethod(req.httpMethod() != null ? req.httpMethod() : HttpMethodType.GET)
                .intervalSeconds(req.intervalSeconds() != null ? req.intervalSeconds() : 60)
                .timeoutMs(req.timeoutMs() != null ? req.timeoutMs() : 5000)
                .expectedStatus(req.expectedStatus() != null ? req.expectedStatus() : 200)
                .failureThreshold(req.failureThreshold() != null ? req.failureThreshold() : 3)
                .recoveryThreshold(req.recoveryThreshold() != null ? req.recoveryThreshold() : 2)
                .isPublic(req.isPublic() != null ? req.isPublic() : true)
                .status(MonitorStatus.ACTIVE)
                .build();

        Monitor saved = monitorRepository.save(monitor);
        // Step 3 දී මෙතනින් Redis monitors:due queue එකට schedule කරන line එක එකතු වෙනවා
        eventPublisher.publishEvent(MonitorScheduleEvent.upsert(MonitorScheduleConfig.from(saved), true));
        return MonitorResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<MonitorResponse> listMonitors(UUID workspaceId) {
        return monitorRepository.findAllByWorkspaceIdOrderByCreatedAtDesc(workspaceId)
                .stream()
                .map(MonitorResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public MonitorResponse getMonitor(UUID workspaceId, UUID monitorId) {
        Monitor monitor = monitorRepository.findByIdAndWorkspaceId(monitorId, workspaceId)
                .orElseThrow(() -> new ResourceNotFoundException("Monitor not found: " + monitorId));
        return MonitorResponse.from(monitor);
    }

    @Transactional
    public MonitorResponse updateMonitor(UUID workspaceId, UUID monitorId, UpdateMonitorRequest req) {
        Monitor monitor = monitorRepository.findByIdAndWorkspaceId(monitorId, workspaceId)
                .orElseThrow(() -> new ResourceNotFoundException("Monitor not found: " + monitorId));

        boolean wasPaused = monitor.getStatus() == MonitorStatus.PAUSED;

        if (req.name() != null) monitor.setName(req.name());
        if (req.targetUrl() != null) monitor.setTargetUrl(req.targetUrl());
        if (req.intervalSeconds() != null) monitor.setIntervalSeconds(req.intervalSeconds());
        if (req.timeoutMs() != null) monitor.setTimeoutMs(req.timeoutMs());
        if (req.expectedStatus() != null) monitor.setExpectedStatus(req.expectedStatus());
        if (req.failureThreshold() != null) monitor.setFailureThreshold(req.failureThreshold());
        if (req.status() != null) monitor.setStatus(req.status());
        if (req.isPublic() != null) monitor.setIsPublic(req.isPublic());

        Monitor saved = monitorRepository.save(monitor);

        if (saved.getStatus() == MonitorStatus.PAUSED) {
            // Pause කළොත් worker ලා check කරන එක නවත්තන්න Redis එකෙන් අයින් කරනවා
            eventPublisher.publishEvent(MonitorScheduleEvent.remove(saved.getId()));
        } else {
            // PAUSED ඉඳන් ආයෙ ACTIVE කළා නම් විතරක් scheduleImmediately = true
            eventPublisher.publishEvent(
                    MonitorScheduleEvent.upsert(MonitorScheduleConfig.from(saved), wasPaused)
            );
        }

        return MonitorResponse.from(saved);
    }

    @Transactional
    public void deleteMonitor(UUID workspaceId, UUID monitorId) {
        Monitor monitor = monitorRepository.findByIdAndWorkspaceId(monitorId, workspaceId)
                .orElseThrow(() -> new ResourceNotFoundException("Monitor not found: " + monitorId));
        monitorRepository.delete(monitor);
    }
}
