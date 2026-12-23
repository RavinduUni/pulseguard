package com.example.event;

import com.example.dto.MonitorScheduleConfig;

import java.util.UUID;

public record MonitorScheduleEvent(
        Action action,
        UUID monitorId,
        MonitorScheduleConfig config,
        boolean scheduleImmediately
) {
    public enum Action {
        UPSERT,
        REMOVE
    }

    public static MonitorScheduleEvent upsert(MonitorScheduleConfig config, boolean scheduleImmediately) {
        return new MonitorScheduleEvent(Action.UPSERT, config.monitorId(), config, scheduleImmediately);
    }

    public static MonitorScheduleEvent remove(UUID monitorId) {
        return new MonitorScheduleEvent(Action.REMOVE, monitorId, null, false);
    }
}
