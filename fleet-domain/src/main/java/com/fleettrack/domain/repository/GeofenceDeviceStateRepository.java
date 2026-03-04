package com.fleettrack.domain.repository;

import com.fleettrack.domain.entity.GeofenceDeviceState;
import com.fleettrack.domain.entity.GeofenceDeviceStateId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface GeofenceDeviceStateRepository extends JpaRepository<GeofenceDeviceState, GeofenceDeviceStateId> {

    List<GeofenceDeviceState> findByDeviceId(UUID deviceId);

    /**
     * Get the current inside/outside state for a device against all nearby geofences.
     */
    @Query("SELECT s FROM GeofenceDeviceState s WHERE s.deviceId = :deviceId AND s.geofenceId IN :geofenceIds")
    List<GeofenceDeviceState> findByDeviceIdAndGeofenceIds(
            @Param("deviceId") UUID deviceId,
            @Param("geofenceIds") List<UUID> geofenceIds);
}

