package com.fleettrack.alerting.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fleettrack.common.dto.PositionEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Consumes position events from Redis Stream and delegates
 * to GeofenceEvaluationService for geofence checks.
 *
 * In production, use Redis Stream consumer groups for load balancing
 * across multiple fleet-alerting instances.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PositionEventConsumer {

    private static final String STREAM_KEY = "fleet:positions";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final GeofenceEvaluationService geofenceService;

    private String lastId = "0-0";

    @Scheduled(fixedDelay = 100) // Poll every 100ms
    public void consumePositionEvents() {
        try {
            @SuppressWarnings("unchecked")
            List<MapRecord<String, Object, Object>> records = redisTemplate.opsForStream()
                    .read(StreamOffset.create(STREAM_KEY, ReadOffset.from(lastId)));

            if (records == null || records.isEmpty()) {
                return;
            }

            for (MapRecord<String, Object, Object> record : records) {
                try {
                    String data = (String) record.getValue().get("data");
                    PositionEvent event = objectMapper.readValue(data, PositionEvent.class);

                    // Evaluate geofences for this position
                    geofenceService.evaluate(event);

                    lastId = record.getId().getValue();
                } catch (Exception e) {
                    log.error("Error processing position event: {}", e.getMessage(), e);
                    lastId = record.getId().getValue(); // Skip bad messages
                }
            }
        } catch (Exception e) {
            log.debug("Redis stream read error (may not exist yet): {}", e.getMessage());
        }
    }
}

