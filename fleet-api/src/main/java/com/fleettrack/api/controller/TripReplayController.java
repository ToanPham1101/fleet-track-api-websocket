package com.fleettrack.api.controller;

import com.fleettrack.common.exception.ResourceNotFoundException;
import com.fleettrack.common.tenant.TenantContext;
import com.fleettrack.domain.entity.DevicePosition;
import com.fleettrack.domain.repository.DevicePositionRepository;
import com.fleettrack.domain.repository.DeviceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Trip replay: query historical positions for a device within a time range,
 * optionally filtered by a spatial bounding box.
 *
 * Example:
 *   GET /api/v1/devices/{id}/positions?from=2026-03-01T00:00:00Z&to=2026-03-04T00:00:00Z
 *   GET /api/v1/devices/{id}/positions?from=...&to=...&minLat=40.70&maxLat=40.72&minLng=-74.02&maxLng=-74.00
 */
@RestController
@RequestMapping("/api/v1/devices/{deviceId}/positions")
@RequiredArgsConstructor
public class TripReplayController {

    private final DevicePositionRepository positionRepository;
    private final DeviceRepository deviceRepository;

    @GetMapping
    public Page<DevicePosition> getPositions(
            @PathVariable UUID deviceId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) Double minLat,
            @RequestParam(required = false) Double maxLat,
            @RequestParam(required = false) Double minLng,
            @RequestParam(required = false) Double maxLng,
            @PageableDefault(size = 1000) Pageable pageable) {

        UUID tenantId = TenantContext.requireTenantId();

        // Verify device belongs to tenant
        deviceRepository.findByIdAndTenantId(deviceId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Device", deviceId));

        // If bounding box is provided, use spatial query
        if (minLat != null && maxLat != null && minLng != null && maxLng != null) {
            return positionRepository.findByDeviceInBbox(
                    deviceId, tenantId, from, to,
                    minLng, minLat, maxLng, maxLat, pageable);
        }

        return positionRepository.findByDeviceIdAndRecordedAtBetweenOrderByRecordedAtAsc(
                deviceId, from, to, pageable);
    }
}

