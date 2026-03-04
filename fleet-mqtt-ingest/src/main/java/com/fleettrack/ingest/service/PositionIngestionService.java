package com.fleettrack.ingest.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fleettrack.common.dto.PositionEvent;
import com.fleettrack.common.dto.TelemetryPayload;
import com.fleettrack.domain.repository.DeviceRepository;
import com.fleettrack.ingest.config.MqttProperties;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * High-throughput position ingestion service.
 *
 * Positions are enqueued from MQTT callbacks, then batch-inserted into
 * device_positions via JDBC batch for maximum throughput.
 * After DB write, events are published to Redis Streams for
 * downstream consumption (alerting, WebSocket gateway).
 *
 * Design targets: 10,000+ inserts/second per instance.
 */
@Slf4j
@Service
public class PositionIngestionService {

    private static final String REDIS_STREAM_POSITIONS = "fleet:positions";
    private static final GeometryFactory GEOMETRY_FACTORY =
            new GeometryFactory(new PrecisionModel(), 4326);

    private final JdbcTemplate jdbcTemplate;
    private final DeviceRepository deviceRepository;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final MqttProperties properties;

    private final BlockingQueue<PendingPosition> buffer = new LinkedBlockingQueue<>(100_000);

    public PositionIngestionService(JdbcTemplate jdbcTemplate,
                                    DeviceRepository deviceRepository,
                                    StringRedisTemplate redisTemplate,
                                    ObjectMapper objectMapper,
                                    MqttProperties properties) {
        this.jdbcTemplate = jdbcTemplate;
        this.deviceRepository = deviceRepository;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    record PendingPosition(PositionEvent event, TelemetryPayload rawPayload) {}

    /**
     * Called from MQTT callback thread. Non-blocking enqueue.
     */
    public void enqueue(PositionEvent event, TelemetryPayload payload) {
        if (!buffer.offer(new PendingPosition(event, payload))) {
            log.warn("Position buffer full, dropping position for device {}", event.getDeviceSerial());
        }
    }

    /**
     * Scheduled flush: drain buffer and batch-insert.
     * Runs every batchFlushIntervalMs (default 1s).
     */
    @Scheduled(fixedDelayString = "${fleet.mqtt.batch-flush-interval-ms:1000}")
    public void flushBatch() {
        List<PendingPosition> batch = new ArrayList<>(properties.getBatchSize());
        buffer.drainTo(batch, properties.getBatchSize());

        if (batch.isEmpty()) {
            return;
        }

        try {
            batchInsertPositions(batch);
            updateDeviceStatuses(batch);
            publishToRedis(batch);
            log.debug("Flushed {} positions to DB and Redis", batch.size());
        } catch (Exception e) {
            log.error("Error flushing position batch ({} records): {}",
                    batch.size(), e.getMessage(), e);
        }
    }

    /**
     * JDBC batch insert using raw SQL for maximum throughput.
     * Uses ST_SetSRID(ST_MakePoint(lng, lat), 4326) for PostGIS geometry.
     */
    @Transactional
    protected void batchInsertPositions(List<PendingPosition> batch) {
        String sql = """
                INSERT INTO device_positions
                (device_id, tenant_id, location, altitude, speed, heading,
                 ignition, battery_pct, recorded_at, received_at, raw_payload)
                VALUES (?, ?, ST_SetSRID(ST_MakePoint(?, ?), 4326), ?, ?, ?,
                        ?, ?, ?, ?, ?::jsonb)
                """;

        jdbcTemplate.batchUpdate(sql, batch, batch.size(), (ps, item) -> {
            PositionEvent e = item.event();
            TelemetryPayload p = item.rawPayload();
            ps.setObject(1, e.getDeviceId());
            ps.setObject(2, e.getTenantId());
            ps.setDouble(3, e.getLng());
            ps.setDouble(4, e.getLat());
            ps.setDouble(5, e.getAlt());
            ps.setDouble(6, e.getSpeed());
            ps.setDouble(7, e.getHeading());
            ps.setBoolean(8, e.isIgnition());
            ps.setInt(9, p.getBattery());
            ps.setTimestamp(10, Timestamp.from(e.getRecordedAt()));
            ps.setTimestamp(11, Timestamp.from(e.getReceivedAt()));
            try {
                ps.setString(12, objectMapper.writeValueAsString(p));
            } catch (JsonProcessingException ex) {
                ps.setString(12, "{}");
            }
        });
    }

    /**
     * Update device last-seen timestamp and status in a single batch.
     */
    @Transactional
    protected void updateDeviceStatuses(List<PendingPosition> batch) {
        for (PendingPosition item : batch) {
            PositionEvent e = item.event();
            deviceRepository.updateDevicePosition(
                    e.getDeviceId(), e.getLat(), e.getLng(),
                    e.getSpeed(), e.getReceivedAt());
        }
    }

    /**
     * Publish position events to Redis Stream for downstream consumers.
     */
    private void publishToRedis(List<PendingPosition> batch) {
        for (PendingPosition item : batch) {
            try {
                String json = objectMapper.writeValueAsString(item.event());
                redisTemplate.opsForStream()
                        .add(REDIS_STREAM_POSITIONS,
                                java.util.Map.of("data", json));
            } catch (Exception e) {
                log.warn("Failed to publish event to Redis: {}", e.getMessage());
            }
        }
    }

    @PreDestroy
    public void onShutdown() {
        log.info("Flushing remaining {} positions before shutdown", buffer.size());
        flushBatch();
    }
}

