package com.example.service;

import com.example.dto.MonitorScheduleConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class MonitorQueueService {

    private static final String DUE_QUEUE_KEY = "monitors:due";
    private static final String CONFIG_KEY_PREFIX = "monitor:cfg:";

    private static final String CLAIM_DUE_MONITORS_LUA = """
        local dueKey = KEYS[1]
        local now = tonumber(ARGV[1])
        local leaseUntil = tonumber(ARGV[2])
        local batchSize = tonumber(ARGV[3])

        local dueMonitors = redis.call('ZRANGEBYSCORE', dueKey, '-inf', now, 'LIMIT', 0, batchSize)
        for i, monitorId in ipairs(dueMonitors) do
            redis.call('ZADD', dueKey, leaseUntil, monitorId)
        end
        return dueMonitors
        """;

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${worker.batch-size:20}")
    private int batchSize;

    @Value("${worker.lease-seconds:30}")
    private int leaseSeconds;

    @SuppressWarnings("unchecked")
    public List<String> claimDueMonitors(){
        long now = Instant.now().getEpochSecond();
        long leaseUntil = now + leaseSeconds;

        DefaultRedisScript<List> script = new DefaultRedisScript<>();
        script.setScriptText(CLAIM_DUE_MONITORS_LUA);
        script.setResultType(List.class);

        List<String> claimed = redisTemplate.execute(
                script,
                List.of(DUE_QUEUE_KEY),
                String.valueOf(now),
                String.valueOf(leaseUntil),
                String.valueOf(batchSize)
        );

        return claimed != null ? claimed : Collections.emptyList();
    }

    public Optional<MonitorScheduleConfig> getMonitorConfig(String monitorId){

        String json = redisTemplate.opsForValue().get(CONFIG_KEY_PREFIX+monitorId);
        if (json == null){
            return Optional.empty();
        }

        try{
            return Optional.of(objectMapper.readValue(json, MonitorScheduleConfig.class));
        } catch (Exception ex) {
            log.error("Failed to parse config JSON for monitor {}", monitorId, ex);
            return Optional.empty();
        }

    }

    public void reschedule(String monitorId, int intervalSeconds){
        if (Boolean.FALSE.equals(redisTemplate.hasKey(CONFIG_KEY_PREFIX+monitorId))){
            redisTemplate.opsForZSet().remove(DUE_QUEUE_KEY, monitorId);
            return;
        }

        double nextCheckEpochSec = (double) (Instant.now().getEpochSecond() + intervalSeconds);
        redisTemplate.opsForZSet().add(DUE_QUEUE_KEY, monitorId, nextCheckEpochSec);

    }

    public void removeFromQueue(String monitorId){
        redisTemplate.opsForZSet().remove(DUE_QUEUE_KEY, monitorId);
    }



}
