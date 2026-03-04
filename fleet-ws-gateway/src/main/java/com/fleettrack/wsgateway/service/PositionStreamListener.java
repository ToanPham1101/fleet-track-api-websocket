package com.fleettrack.wsgateway.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fleettrack.common.dto.PositionEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Polls Redis Stream "fleet:positions" and delegates to
 * RedisToBroadcastService for WebSocket broadcasting.
 *
 * In production, use consumer groups so multiple ws-gateway instances
 * receive ALL events (each instance needs all events to check local subscriptions).
 * Unlike fleet-alerting which uses consumer groups for load balancing,
 * this uses direct read so every gateway gets every event.
 */
@Slf4j
@Service
@EnableScheduling
@RequiredArgsConstructor
public class PositionStreamListener {

    private static final String STREAM_KEY = "fleet:positions";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final RedisToBroadcastService broadcastService;

    private String lastId = "0-0";

    @Scheduled(fixedDelay = 50) // Poll every 50ms for near-realtime
    public void pollPositions() {
        try {
            @SuppressWarnings("unchecked")
            List<MapRecord<String, Object, Object>> records = redisTemplate.opsForStream()
                    .read(StreamOffset.create(STREAM_KEY, ReadOffset.from(lastId)));

            if (records == null || records.isEmpty()) return;

            for (MapRecord<String, Object, Object> record : records) {
                try {
                    String data = (String) record.getValue().get("data");
                    PositionEvent event = objectMapper.readValue(data, PositionEvent.class);
                    broadcastService.handlePositionEvent(event);
                    lastId = record.getId().getValue();
                } catch (Exception e) {
                    log.error("Error processing position stream record: {}", e.getMessage());
                    lastId = record.getId().getValue();
                }
            }
        } catch (Exception e) {
            log.debug("Redis stream poll error: {}", e.getMessage());
        }
    }
}

