package com.fleettrack.ingest.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fleettrack.common.dto.PositionEvent;
import com.fleettrack.common.dto.TelemetryPayload;
import com.fleettrack.domain.entity.Device;
import com.fleettrack.domain.entity.Tenant;
import com.fleettrack.domain.repository.DeviceRepository;
import com.fleettrack.domain.repository.TenantRepository;
import com.fleettrack.ingest.config.MqttProperties;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttCallback;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * MQTT message listener that:
 * 1. Parses topic to extract tenantSlug and deviceSerial
 * 2. Deserializes JSON telemetry payload
 * 3. Validates timestamp freshness
 * 4. Resolves device from DB (cached)
 * 5. Delegates to PositionIngestionService for batch writes + event publishing
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MqttTelemetryListener implements MqttCallback {

    private final MqttClient mqttClient;
    private final MqttProperties properties;
    private final ObjectMapper objectMapper;
    private final DeviceRepository deviceRepository;
    private final TenantRepository tenantRepository;
    private final PositionIngestionService ingestionService;

    // Simple in-memory cache for tenant slug → UUID resolution
    private final Map<String, UUID> tenantSlugCache = new ConcurrentHashMap<>();

    @PostConstruct
    public void subscribe() throws Exception {
        mqttClient.setCallback(this);
        mqttClient.subscribe(properties.getTopicPattern(), properties.getQos());
        log.info("Subscribed to MQTT topic: {}", properties.getTopicPattern());
    }

    @Override
    public void messageArrived(String topic, MqttMessage message) {
        try {
            // Parse topic: fleet/{tenantSlug}/device/{deviceSerial}/telemetry
            String[] segments = topic.split("/");
            if (segments.length < 5) {
                log.warn("Invalid topic format: {}", topic);
                return;
            }

            String tenantSlug = segments[1];
            String deviceSerial = segments[3];

            // Deserialize payload
            TelemetryPayload payload = objectMapper.readValue(
                    message.getPayload(), TelemetryPayload.class);

            // Validate timestamp freshness
            Instant recordedAt = payload.recordedAt();
            long driftMs = Math.abs(Instant.now().toEpochMilli() - recordedAt.toEpochMilli());
            if (driftMs > properties.getMaxTimestampDriftMs()) {
                log.debug("Rejecting stale telemetry from {}/{}: drift={}ms",
                        tenantSlug, deviceSerial, driftMs);
                return;
            }

            // Resolve device
            // In production, use a Caffeine cache here to avoid DB lookup per message
            Optional<Device> deviceOpt = deviceRepository
                    .findByTenantIdAndDeviceSerial(resolvetenantId(tenantSlug), deviceSerial);

            if (deviceOpt.isEmpty()) {
                log.warn("Unknown device: {}/{}", tenantSlug, deviceSerial);
                return;
            }

            Device device = deviceOpt.get();

            // Build position event
            PositionEvent event = PositionEvent.builder()
                    .deviceId(device.getId())
                    .tenantId(device.getTenantId())
                    .deviceSerial(deviceSerial)
                    .lat(payload.getLat())
                    .lng(payload.getLng())
                    .alt(payload.getAlt())
                    .speed(payload.getSpeed())
                    .heading(payload.getHeading())
                    .ignition(payload.isIgnition())
                    .recordedAt(recordedAt)
                    .receivedAt(Instant.now())
                    .build();

            // Enqueue for batch insert + event publishing
            ingestionService.enqueue(event, payload);

        } catch (Exception e) {
            log.error("Error processing MQTT message on topic {}: {}", topic, e.getMessage(), e);
        }
    }

    @Override
    public void connectionLost(Throwable cause) {
        log.error("MQTT connection lost: {}", cause.getMessage(), cause);
        // Paho auto-reconnect is enabled; reconnection handled by the client
    }

    @Override
    public void deliveryComplete(IMqttDeliveryToken token) {
        // Not used for subscriber
    }

    /**
     * Resolve tenant slug to tenant UUID with in-memory caching.
     */
    private UUID resolvetenantId(String tenantSlug) {
        return tenantSlugCache.computeIfAbsent(tenantSlug, slug ->
                tenantRepository.findBySlug(slug)
                        .map(Tenant::getId)
                        .orElse(null));
    }
}

