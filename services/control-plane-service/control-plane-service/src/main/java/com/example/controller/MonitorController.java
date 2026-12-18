package com.example.controller;

import com.example.dto.CreateMonitorRequest;
import com.example.dto.MonitorResponse;
import com.example.dto.UpdateMonitorRequest;
import com.example.service.MonitorService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
    public ResponseEntity<MonitorResponse> create(@RequestHeader("X-Workspace-Id")UUID workspaceId, @Valid @RequestBody CreateMonitorRequest request){
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(monitorService.createMonitor(workspaceId,request));
    }

    @GetMapping
    public ResponseEntity<List<MonitorResponse>> list(@RequestHeader("X-Workspace-Id") UUID workspaceId){
        return ResponseEntity.ok(monitorService.listMonitors(workspaceId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<MonitorResponse> getOne(@RequestHeader("X-Workspace-Id") UUID workspaceId, @PathVariable UUID id){
        return ResponseEntity.ok(monitorService.getMonitor(workspaceId, id));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<MonitorResponse> update(
            @RequestHeader("X-Workspace-Id") UUID workspaceId,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateMonitorRequest request) {
        return ResponseEntity.ok(monitorService.updateMonitor(workspaceId, id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete( @RequestHeader("X-Workspace-Id") UUID workspaceId, @PathVariable UUID id) {
        monitorService.deleteMonitor(workspaceId, id);
        return ResponseEntity.noContent().build();
    }
}
