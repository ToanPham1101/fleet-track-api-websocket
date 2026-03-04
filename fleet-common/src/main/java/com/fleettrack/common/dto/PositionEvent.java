package com.fleettrack.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/**
 * Internal event published after a device position is ingested.
 * Consumed by fleet-alerting (geofence eval) and fleet-ws-gateway (broadcast).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PositionEvent {

    private UUID deviceId;
    private UUID tenantId;
    private String deviceSerial;
    private double lat;
    private double lng;
    private double alt;
    private double speed;
    private double heading;
    private boolean ignition;
    private Instant recordedAt;
    private Instant receivedAt;
}

