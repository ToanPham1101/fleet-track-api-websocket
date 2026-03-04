package com.fleettrack.api.dto;

import com.fleettrack.domain.entity.Device;
import lombok.Builder;

import java.time.Instant;
import java.util.UUID;

@Builder
public record DeviceResponse(
        UUID id,
        String deviceSerial,
        String label,
        Device.DeviceType type,
        Device.DeviceStatus status,
        Double lastLat,
        Double lastLng,
        Double lastSpeed,
        Instant lastSeenAt,
        Instant createdAt
) {
    public static DeviceResponse from(Device device) {
        return DeviceResponse.builder()
                .id(device.getId())
                .deviceSerial(device.getDeviceSerial())
                .label(device.getLabel())
                .type(device.getType())
                .status(device.getStatus())
                .lastLat(device.getLastLat())
                .lastLng(device.getLastLng())
                .lastSpeed(device.getLastSpeed())
                .lastSeenAt(device.getLastSeenAt())
                .createdAt(device.getCreatedAt())
                .build();
    }
}

