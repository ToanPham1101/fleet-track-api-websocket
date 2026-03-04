package com.fleettrack.api.controller;

import com.fleettrack.api.dto.GeofenceRequest;
import com.fleettrack.api.dto.GeofenceResponse;
import com.fleettrack.common.exception.ResourceNotFoundException;
import com.fleettrack.common.tenant.TenantContext;
import com.fleettrack.domain.entity.Geofence;
import com.fleettrack.domain.repository.GeofenceRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.geojson.GeoJsonReader;
import org.locationtech.jts.io.geojson.GeoJsonWriter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/geofences")
@RequiredArgsConstructor
public class GeofenceController {

    private final GeofenceRepository geofenceRepository;

    @GetMapping
    public List<GeofenceResponse> listGeofences() {
        UUID tenantId = TenantContext.requireTenantId();
        GeoJsonWriter writer = new GeoJsonWriter();
        return geofenceRepository.findByTenantIdAndActiveTrue(tenantId).stream()
                .map(g -> GeofenceResponse.from(g, writer))
                .toList();
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR')")
    public ResponseEntity<GeofenceResponse> createGeofence(@Valid @RequestBody GeofenceRequest request) {
        UUID tenantId = TenantContext.requireTenantId();

        Geometry boundary = parseGeoJson(request.boundaryGeoJson());
        boundary.setSRID(4326);

        Geofence geofence = Geofence.builder()
                .tenantId(tenantId)
                .name(request.name())
                .type(request.type() != null ? request.type() : Geofence.GeofenceType.INCLUSION)
                .boundary(boundary)
                .speedLimitKmh(request.speedLimitKmh())
                .dwellThresholdSeconds(request.dwellThresholdSeconds())
                .alertCooldownSeconds(request.alertCooldownSeconds() != null
                        ? request.alertCooldownSeconds() : 60)
                .build();

        geofence = geofenceRepository.save(geofence);
        GeoJsonWriter writer = new GeoJsonWriter();
        return ResponseEntity.status(HttpStatus.CREATED).body(GeofenceResponse.from(geofence, writer));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR')")
    public GeofenceResponse updateGeofence(@PathVariable UUID id,
                                           @Valid @RequestBody GeofenceRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        Geofence geofence = geofenceRepository.findById(id)
                .filter(g -> g.getTenantId().equals(tenantId))
                .orElseThrow(() -> new ResourceNotFoundException("Geofence", id));

        geofence.setName(request.name());
        if (request.type() != null) geofence.setType(request.type());
        if (request.boundaryGeoJson() != null) {
            Geometry boundary = parseGeoJson(request.boundaryGeoJson());
            boundary.setSRID(4326);
            geofence.setBoundary(boundary);
        }
        geofence.setSpeedLimitKmh(request.speedLimitKmh());
        geofence.setDwellThresholdSeconds(request.dwellThresholdSeconds());
        if (request.alertCooldownSeconds() != null) {
            geofence.setAlertCooldownSeconds(request.alertCooldownSeconds());
        }

        geofence = geofenceRepository.save(geofence);
        GeoJsonWriter writer = new GeoJsonWriter();
        return GeofenceResponse.from(geofence, writer);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteGeofence(@PathVariable UUID id) {
        UUID tenantId = TenantContext.requireTenantId();
        Geofence geofence = geofenceRepository.findById(id)
                .filter(g -> g.getTenantId().equals(tenantId))
                .orElseThrow(() -> new ResourceNotFoundException("Geofence", id));
        geofenceRepository.delete(geofence);
        return ResponseEntity.noContent().build();
    }

    private Geometry parseGeoJson(String geoJson) {
        try {
            GeoJsonReader reader = new GeoJsonReader();
            return reader.read(geoJson);
        } catch (ParseException e) {
            throw new IllegalArgumentException("Invalid GeoJSON: " + e.getMessage());
        }
    }
}

