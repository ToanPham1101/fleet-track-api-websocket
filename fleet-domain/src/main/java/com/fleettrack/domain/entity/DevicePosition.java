package com.fleettrack.domain.entity;

import jakarta.persistence.*;
import lombok.*;
import org.locationtech.jts.geom.Point;

import java.time.Instant;
import java.util.UUID;

/**
 * High-volume table — stores every GPS position received.
 * Partitioned by recorded_at (monthly) in PostgreSQL.
 * Uses PostGIS GEOMETRY(Point, 4326) for spatial indexing.
 */
@Entity
@Table(name = "device_positions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DevicePosition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "device_id", nullable = false)
    private UUID deviceId;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    /**
     * PostGIS Point geometry in WGS84 (SRID 4326).
     */
    @Column(name = "location", columnDefinition = "geometry(Point,4326)", nullable = false)
    private Point location;

    @Column
    private Double altitude;

    @Column
    private Double speed;

    @Column
    private Double heading;

    @Column
    private Boolean ignition;

    @Column(name = "battery_pct")
    private Integer batteryPct;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "raw_payload", columnDefinition = "jsonb")
    private String rawPayload;
}

