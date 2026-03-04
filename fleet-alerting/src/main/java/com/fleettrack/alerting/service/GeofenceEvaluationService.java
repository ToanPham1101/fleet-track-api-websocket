package com.fleettrack.alerting.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fleettrack.common.dto.AlertEvent;
import com.fleettrack.common.dto.PositionEvent;
import com.fleettrack.domain.entity.Alert;
import com.fleettrack.domain.entity.Geofence;
import com.fleettrack.domain.entity.GeofenceDeviceState;
import com.fleettrack.domain.entity.GeofenceDeviceStateId;
import com.fleettrack.domain.repository.AlertRepository;
import com.fleettrack.domain.repository.GeofenceDeviceStateRepository;
import com.fleettrack.domain.repository.GeofenceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Core geofence evaluation engine.
 *
 * For each incoming position event:
 * 1. Pre-filter nearby geofences using ST_DWithin (5km radius) — done in repository
 * 2. For each nearby geofence, evaluate ST_Contains(boundary, point)
 * 3. Compare with previous device-geofence state to detect ENTER/EXIT transitions
 * 4. Generate alerts with cooldown suppression
 * 5. Publish alert events to Redis for WebSocket gateway
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GeofenceEvaluationService {

    private static final double NEARBY_RADIUS_METERS = 5000.0;
    private static final String REDIS_CHANNEL_ALERTS = "fleet:alerts";

    private final GeofenceRepository geofenceRepository;
    private final GeofenceDeviceStateRepository stateRepository;
    private final AlertRepository alertRepository;
    private final JdbcTemplate jdbcTemplate;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    /**
     * Evaluate a device position against all nearby active geofences.
     */
    @Transactional
    public List<AlertEvent> evaluate(PositionEvent position) {
        List<AlertEvent> generatedAlerts = new ArrayList<>();

        // 1. Find nearby active geofences (pre-filtered by ST_DWithin in PostGIS)
        List<Geofence> nearbyGeofences = geofenceRepository.findNearbyActiveGeofences(
                position.getTenantId(), position.getLat(), position.getLng(), NEARBY_RADIUS_METERS);

        if (nearbyGeofences.isEmpty()) {
            return generatedAlerts;
        }

        // 2. Get current device-geofence states
        List<UUID> geofenceIds = nearbyGeofences.stream().map(Geofence::getId).toList();
        Map<UUID, GeofenceDeviceState> currentStates = stateRepository
                .findByDeviceIdAndGeofenceIds(position.getDeviceId(), geofenceIds)
                .stream()
                .collect(Collectors.toMap(GeofenceDeviceState::getGeofenceId, Function.identity()));

        // 3. For each geofence, check containment via PostGIS
        for (Geofence geofence : nearbyGeofences) {
            boolean insideNow = checkContainment(position.getLng(), position.getLat(), geofence.getId());
            GeofenceDeviceState prevState = currentStates.get(geofence.getId());
            boolean insidePrev = prevState != null && prevState.isInside();

            // 4. Detect transition
            if (insideNow && !insidePrev) {
                // ENTER transition
                AlertEvent alert = handleEnter(position, geofence, prevState);
                if (alert != null) generatedAlerts.add(alert);

            } else if (!insideNow && insidePrev) {
                // EXIT transition
                AlertEvent alert = handleExit(position, geofence, prevState);
                if (alert != null) generatedAlerts.add(alert);

            } else if (insideNow && insidePrev && geofence.getDwellThresholdSeconds() != null) {
                // Check dwell time
                AlertEvent alert = handleDwell(position, geofence, prevState);
                if (alert != null) generatedAlerts.add(alert);
            }

            // 5. Check speed zone violation
            if (insideNow && geofence.getType() == Geofence.GeofenceType.SPEED_ZONE
                    && geofence.getSpeedLimitKmh() != null
                    && position.getSpeed() > geofence.getSpeedLimitKmh()) {
                AlertEvent alert = handleSpeeding(position, geofence);
                if (alert != null) generatedAlerts.add(alert);
            }

            // 6. Update state
            updateState(position.getDeviceId(), geofence.getId(), insideNow, prevState);
        }

        // 7. Publish alerts to Redis
        for (AlertEvent alert : generatedAlerts) {
            publishAlert(alert);
        }

        return generatedAlerts;
    }

    /**
     * PostGIS containment check: ST_Contains(geofence.boundary, point)
     */
    private boolean checkContainment(double lng, double lat, UUID geofenceId) {
        Boolean result = jdbcTemplate.queryForObject(
                """
                SELECT ST_Contains(g.boundary, ST_SetSRID(ST_MakePoint(?, ?), 4326))
                FROM geofences g WHERE g.id = ?
                """,
                Boolean.class, lng, lat, geofenceId);
        return Boolean.TRUE.equals(result);
    }

    private AlertEvent handleEnter(PositionEvent pos, Geofence geofence, GeofenceDeviceState prevState) {
        // Cooldown check
        if (isCooldownActive(pos.getDeviceId(), geofence.getId(),
                Alert.AlertType.GEOFENCE_ENTER, geofence.getAlertCooldownSeconds())) {
            return null;
        }

        Alert alert = Alert.builder()
                .tenantId(pos.getTenantId())
                .deviceId(pos.getDeviceId())
                .geofenceId(geofence.getId())
                .alertType(Alert.AlertType.GEOFENCE_ENTER)
                .severity(geofence.getType() == Geofence.GeofenceType.EXCLUSION
                        ? Alert.Severity.CRITICAL : Alert.Severity.INFO)
                .message(String.format("Device %s entered geofence '%s'",
                        pos.getDeviceSerial(), geofence.getName()))
                .build();
        alertRepository.save(alert);

        return toAlertEvent(alert, pos, geofence);
    }

    private AlertEvent handleExit(PositionEvent pos, Geofence geofence, GeofenceDeviceState prevState) {
        if (isCooldownActive(pos.getDeviceId(), geofence.getId(),
                Alert.AlertType.GEOFENCE_EXIT, geofence.getAlertCooldownSeconds())) {
            return null;
        }

        Alert alert = Alert.builder()
                .tenantId(pos.getTenantId())
                .deviceId(pos.getDeviceId())
                .geofenceId(geofence.getId())
                .alertType(Alert.AlertType.GEOFENCE_EXIT)
                .severity(geofence.getType() == Geofence.GeofenceType.INCLUSION
                        ? Alert.Severity.WARNING : Alert.Severity.INFO)
                .message(String.format("Device %s exited geofence '%s'",
                        pos.getDeviceSerial(), geofence.getName()))
                .build();
        alertRepository.save(alert);

        return toAlertEvent(alert, pos, geofence);
    }

    private AlertEvent handleDwell(PositionEvent pos, Geofence geofence, GeofenceDeviceState prevState) {
        if (prevState.getEnteredAt() == null) return null;

        long dwellSeconds = Instant.now().getEpochSecond() - prevState.getEnteredAt().getEpochSecond();
        if (dwellSeconds < geofence.getDwellThresholdSeconds()) return null;

        if (isCooldownActive(pos.getDeviceId(), geofence.getId(),
                Alert.AlertType.DWELL, geofence.getAlertCooldownSeconds())) {
            return null;
        }

        Alert alert = Alert.builder()
                .tenantId(pos.getTenantId())
                .deviceId(pos.getDeviceId())
                .geofenceId(geofence.getId())
                .alertType(Alert.AlertType.DWELL)
                .severity(Alert.Severity.WARNING)
                .message(String.format("Device %s has been in geofence '%s' for %d minutes",
                        pos.getDeviceSerial(), geofence.getName(), dwellSeconds / 60))
                .build();
        alertRepository.save(alert);

        return toAlertEvent(alert, pos, geofence);
    }

    private AlertEvent handleSpeeding(PositionEvent pos, Geofence geofence) {
        if (isCooldownActive(pos.getDeviceId(), geofence.getId(),
                Alert.AlertType.SPEEDING, geofence.getAlertCooldownSeconds())) {
            return null;
        }

        Alert alert = Alert.builder()
                .tenantId(pos.getTenantId())
                .deviceId(pos.getDeviceId())
                .geofenceId(geofence.getId())
                .alertType(Alert.AlertType.SPEEDING)
                .severity(Alert.Severity.CRITICAL)
                .message(String.format("Device %s speeding at %.1f km/h in '%s' (limit: %d km/h)",
                        pos.getDeviceSerial(), pos.getSpeed(),
                        geofence.getName(), geofence.getSpeedLimitKmh()))
                .build();
        alertRepository.save(alert);

        return toAlertEvent(alert, pos, geofence);
    }

    private boolean isCooldownActive(UUID deviceId, UUID geofenceId,
                                     Alert.AlertType type, int cooldownSeconds) {
        Instant since = Instant.now().minusSeconds(cooldownSeconds);
        return alertRepository.existsRecentAlert(deviceId, geofenceId, type, since);
    }

    private void updateState(UUID deviceId, UUID geofenceId, boolean insideNow,
                             GeofenceDeviceState prevState) {
        Instant now = Instant.now();
        if (prevState == null) {
            GeofenceDeviceState state = GeofenceDeviceState.builder()
                    .deviceId(deviceId)
                    .geofenceId(geofenceId)
                    .inside(insideNow)
                    .enteredAt(insideNow ? now : null)
                    .updatedAt(now)
                    .build();
            stateRepository.save(state);
        } else {
            prevState.setInside(insideNow);
            if (insideNow && !prevState.isInside()) {
                prevState.setEnteredAt(now);
            } else if (!insideNow) {
                prevState.setEnteredAt(null);
            }
            prevState.setUpdatedAt(now);
            stateRepository.save(prevState);
        }
    }

    private AlertEvent toAlertEvent(Alert alert, PositionEvent pos, Geofence geofence) {
        return AlertEvent.builder()
                .alertId(alert.getId())
                .tenantId(alert.getTenantId())
                .deviceId(alert.getDeviceId())
                .deviceSerial(pos.getDeviceSerial())
                .geofenceId(geofence.getId())
                .geofenceName(geofence.getName())
                .alertType(AlertEvent.AlertType.valueOf(alert.getAlertType().name()))
                .severity(AlertEvent.Severity.valueOf(alert.getSeverity().name()))
                .message(alert.getMessage())
                .createdAt(alert.getCreatedAt())
                .build();
    }

    private void publishAlert(AlertEvent alertEvent) {
        try {
            String json = objectMapper.writeValueAsString(alertEvent);
            redisTemplate.convertAndSend(REDIS_CHANNEL_ALERTS, json);
        } catch (Exception e) {
            log.error("Failed to publish alert to Redis: {}", e.getMessage());
        }
    }
}

