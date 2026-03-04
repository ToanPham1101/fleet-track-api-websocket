package com.fleettrack.domain.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Tracks whether a device is currently inside a geofence.
 * Used to detect ENTER/EXIT transitions on each position update.
 */
@Entity
@Table(name = "geofence_device_state")
@IdClass(GeofenceDeviceStateId.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GeofenceDeviceState {

    @Id
    @Column(name = "device_id")
    private UUID deviceId;

    @Id
    @Column(name = "geofence_id")
    private UUID geofenceId;

    @Column(nullable = false)
    private boolean inside;

    @Column(name = "entered_at")
    private Instant enteredAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}

