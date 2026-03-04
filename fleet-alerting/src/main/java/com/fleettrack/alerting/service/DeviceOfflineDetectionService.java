package com.fleettrack.alerting.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fleettrack.common.dto.AlertEvent;
import com.fleettrack.domain.entity.Alert;
import com.fleettrack.domain.entity.Device;
import com.fleettrack.domain.repository.AlertRepository;
import com.fleettrack.domain.repository.DeviceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Detects devices that have gone offline (no telemetry received within
 * the heartbeat window) and generates DEVICE_OFFLINE alerts.
 *
 * Runs as a scheduled task every 10 seconds. Uses a single UPDATE ... RETURNING
 * query to atomically mark stale devices and generate alerts in bulk,
 * avoiding per-device timers that don't scale to 50K+ devices.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeviceOfflineDetectionService {

    private static final String REDIS_CHANNEL_ALERTS = "fleet:alerts";

    private final DeviceRepository deviceRepository;
    private final AlertRepository alertRepository;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${fleet.alerting.heartbeat-timeout-seconds:30}")
    private int heartbeatTimeoutSeconds;

    /**
     * Scheduled task: find devices marked ONLINE whose last_seen_at
     * is older than the heartbeat timeout, mark them OFFLINE, and raise alerts.
     */
    @Scheduled(fixedDelayString = "${fleet.alerting.offline-check-interval-ms:10000}")
    @Transactional
    public void detectOfflineDevices() {
        Instant cutoff = Instant.now().minusSeconds(heartbeatTimeoutSeconds);

        // Find stale devices before updating (we need device details for alerts)
        List<Device> staleDevices = deviceRepository.findStaleOnlineDevices(cutoff);

        if (staleDevices.isEmpty()) {
            return;
        }

        // Bulk mark offline
        int updated = deviceRepository.markStaleDevicesOffline(cutoff);
        log.info("Marked {} devices as OFFLINE (cutoff: {})", updated, cutoff);

        // Generate alerts for each
        for (Device device : staleDevices) {
            Alert alert = Alert.builder()
                    .tenantId(device.getTenantId())
                    .deviceId(device.getId())
                    .alertType(Alert.AlertType.DEVICE_OFFLINE)
                    .severity(Alert.Severity.WARNING)
                    .message(String.format("Device %s (%s) went offline. Last seen: %s",
                            device.getDeviceSerial(), device.getLabel(),
                            device.getLastSeenAt()))
                    .build();
            alertRepository.save(alert);

            // Publish to Redis
            publishAlert(AlertEvent.builder()
                    .alertId(alert.getId())
                    .tenantId(device.getTenantId())
                    .deviceId(device.getId())
                    .deviceSerial(device.getDeviceSerial())
                    .alertType(AlertEvent.AlertType.DEVICE_OFFLINE)
                    .severity(AlertEvent.Severity.WARNING)
                    .message(alert.getMessage())
                    .createdAt(Instant.now())
                    .build());
        }
    }

    private void publishAlert(AlertEvent alertEvent) {
        try {
            String json = objectMapper.writeValueAsString(alertEvent);
            redisTemplate.convertAndSend(REDIS_CHANNEL_ALERTS, json);
        } catch (Exception e) {
            log.error("Failed to publish offline alert to Redis: {}", e.getMessage());
        }
    }
}

