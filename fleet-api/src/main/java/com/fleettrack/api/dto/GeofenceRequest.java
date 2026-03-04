package com.fleettrack.api.dto;

import com.fleettrack.domain.entity.Geofence;
import jakarta.validation.constraints.NotBlank;

public record GeofenceRequest(
        @NotBlank String name,
        Geofence.GeofenceType type,
        @NotBlank String boundaryGeoJson,
        Integer speedLimitKmh,
        Integer dwellThresholdSeconds,
        Integer alertCooldownSeconds
) {}

