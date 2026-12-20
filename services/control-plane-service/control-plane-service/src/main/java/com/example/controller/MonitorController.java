package com.example.controller;

import com.example.dto.CreateMonitorRequest;
import com.example.dto.MonitorResponse;
import com.example.dto.UpdateMonitorRequest;
import com.example.security.UserPrincipal;
import com.example.service.MonitorService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/monitors")
public class MonitorController {

    private final MonitorService monitorService;

    public MonitorController(MonitorService monitorService) {
        this.monitorService = monitorService;
    }

    @PostMapping
    public ResponseEntity<MonitorResponse> create(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateMonitorRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(monitorService.createMonitor(principal.getWorkspaceId(), request));
    }

    @GetMapping
    public ResponseEntity<List<MonitorResponse>> list(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(monitorService.listMonitors(principal.getWorkspaceId()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<MonitorResponse> getOne(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id) {
        return ResponseEntity.ok(monitorService.getMonitor(principal.getWorkspaceId(), id));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<MonitorResponse> update(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateMonitorRequest request) {
        return ResponseEntity.ok(monitorService.updateMonitor(principal.getWorkspaceId(), id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id) {
        monitorService.deleteMonitor(principal.getWorkspaceId(), id);
        return ResponseEntity.noContent().build();
    }
}
