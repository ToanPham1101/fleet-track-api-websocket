package com.fleettrack.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * DTO representing a device telemetry payload received via MQTT.
 * Maps 1:1 with the JSON published by GPS trackers.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TelemetryPayload {

    private long ts;           // epoch millis from device
    private double lat;
    private double lng;
    private double alt;
    private double speed;      // km/h
    private double heading;    // degrees 0-360
    private int battery;       // percent
    private boolean ignition;
    private long odometer;     // meters

    public Instant recordedAt() {
        return Instant.ofEpochMilli(ts);
    }
}

