package com.fleettrack.api.dto;

import com.fleettrack.domain.entity.Geofence;
import lombok.Builder;
import org.locationtech.jts.io.geojson.GeoJsonWriter;

import java.time.Instant;
import java.util.UUID;

@Builder
public record GeofenceResponse(
        UUID id,
        String name,
        Geofence.GeofenceType type,
        String boundaryGeoJson,
        Integer speedLimitKmh,
        Integer dwellThresholdSeconds,
        Integer alertCooldownSeconds,
        boolean active,
        Instant createdAt
) {
    public static GeofenceResponse from(Geofence geofence, GeoJsonWriter writer) {
        return GeofenceResponse.builder()
                .id(geofence.getId())
                .name(geofence.getName())
                .type(geofence.getType())
                .boundaryGeoJson(writer.write(geofence.getBoundary()))
                .speedLimitKmh(geofence.getSpeedLimitKmh())
                .dwellThresholdSeconds(geofence.getDwellThresholdSeconds())
                .alertCooldownSeconds(geofence.getAlertCooldownSeconds())
                .active(geofence.isActive())
                .createdAt(geofence.getCreatedAt())
                .build();
    }
}

