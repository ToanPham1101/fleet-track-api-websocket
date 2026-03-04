package com.fleettrack.domain.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.locationtech.jts.geom.Geometry;

import java.time.Instant;
import java.util.UUID;

/**
 * A geofence boundary (polygon) with type and optional speed limit.
 * Uses PostGIS GEOMETRY(Polygon, 4326).
 */
@Entity
@Table(name = "geofences")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Geofence {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private GeofenceType type = GeofenceType.INCLUSION;

    /**
     * PostGIS polygon geometry in WGS84.
     */
    @Column(name = "boundary", columnDefinition = "geometry(Polygon,4326)", nullable = false)
    private Geometry boundary;

    @Column(name = "speed_limit_kmh")
    private Integer speedLimitKmh;

    @Column(name = "dwell_threshold_seconds")
    private Integer dwellThresholdSeconds;

    @Column(name = "alert_cooldown_seconds")
    @Builder.Default
    private Integer alertCooldownSeconds = 60;

    @Column(columnDefinition = "jsonb")
    private String metadata;

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    public enum GeofenceType {
        INCLUSION, EXCLUSION, SPEED_ZONE
    }
}

