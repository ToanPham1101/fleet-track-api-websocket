package com.fleettrack.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/**
 * Alert event published when a geofence transition, speeding,
 * or device status change is detected.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AlertEvent {

    private UUID alertId;
    private UUID tenantId;
    private UUID deviceId;
    private String deviceSerial;
    private UUID geofenceId;
    private String geofenceName;
    private AlertType alertType;
    private Severity severity;
    private String message;
    private Instant createdAt;

    public enum AlertType {
        GEOFENCE_ENTER, GEOFENCE_EXIT, DWELL,
        SPEEDING, DEVICE_OFFLINE, DEVICE_ONLINE
    }

    public enum Severity {
        INFO, WARNING, CRITICAL
    }
}

