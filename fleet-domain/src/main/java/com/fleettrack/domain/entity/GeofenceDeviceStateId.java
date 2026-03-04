package com.fleettrack.domain.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class GeofenceDeviceStateId implements Serializable {
    private UUID deviceId;
    private UUID geofenceId;
}

