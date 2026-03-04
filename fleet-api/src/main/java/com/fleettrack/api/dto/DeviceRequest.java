package com.fleettrack.api.dto;

import com.fleettrack.domain.entity.Device;
import jakarta.validation.constraints.NotBlank;

public record DeviceRequest(
        @NotBlank String deviceSerial,
        String label,
        Device.DeviceType type
) {}

