package com.example.service;

import com.example.event.MonitorScheduleEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.json.JsonParseException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;

@Slf4j
@Component
@RequiredArgsConstructor
public class MonitorRedisSyncListener {
    public static final String DUE_QUEUE_KEY = "monitors:due";
    public static final String CONFIG_KEY_PREFIX = "monitor:cfg:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMonitorScheduleEvent(MonitorScheduleEvent event) {
        String monitorId = event.monitorId().toString();
        String configKey = CONFIG_KEY_PREFIX + monitorId;

        try {
            if (event.action() == MonitorScheduleEvent.Action.REMOVE) {
                redisTemplate.opsForZSet().remove(DUE_QUEUE_KEY, monitorId);
                redisTemplate.delete(configKey);
                log.info("Removed monitor {} from Redis schedule", monitorId);
                return;
            }

            // 1. Monitor config JSON එක Redis String key එකේ save/update කරනවා
            String configJson = objectMapper.writeValueAsString(event.config());
            redisTemplate.opsForValue().set(configKey, configJson);

            // 2. monitors:due Sorted Set එකට schedule කරනවා
            double nowEpochSec = (double) Instant.now().getEpochSecond();
            if (event.scheduleImmediately()) {
                // අලුතින් create කළාම හෝ PAUSED ඉඳන් resume කළාම දැන්ම check වෙන්න ZADD කරනවා
                redisTemplate.opsForZSet().add(DUE_QUEUE_KEY, monitorId, nowEpochSec);
            } else {
                // URL/timeout විතරක් edit කළාම දැනට තියෙන schedule time එක reset නොකර, නැත්නම් විතරක් add කරනවා (ZADD NX)
                redisTemplate.opsForZSet().addIfAbsent(DUE_QUEUE_KEY, monitorId, nowEpochSec);
            }

            log.info("Synced monitor {} to Redis (immediate={})", monitorId, event.scheduleImmediately());
        } catch (JacksonException ex) {
            log.error("Failed to serialize monitor config for {}", monitorId, ex);
        } catch (Exception ex) {
            log.error("Failed to sync monitor {} with Redis", monitorId, ex);
        }
    }
}
