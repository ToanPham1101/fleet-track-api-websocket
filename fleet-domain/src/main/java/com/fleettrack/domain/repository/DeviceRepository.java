package com.fleettrack.domain.repository;

import com.fleettrack.domain.entity.Device;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeviceRepository extends JpaRepository<Device, UUID> {

    List<Device> findByTenantId(UUID tenantId);

    Optional<Device> findByTenantIdAndDeviceSerial(UUID tenantId, String deviceSerial);

    Optional<Device> findByIdAndTenantId(UUID id, UUID tenantId);

    @Query("SELECT COUNT(d) FROM Device d WHERE d.tenantId = :tenantId AND d.status = 'ONLINE'")
    long countOnlineByTenantId(@Param("tenantId") UUID tenantId);

    @Query("SELECT COUNT(d) FROM Device d WHERE d.tenantId = :tenantId AND d.status = 'OFFLINE'")
    long countOfflineByTenantId(@Param("tenantId") UUID tenantId);

    /**
     * Find devices that haven't reported within the heartbeat window.
     * Used by the offline-detection scheduled task.
     */
    @Query("SELECT d FROM Device d WHERE d.status = 'ONLINE' AND d.lastSeenAt < :cutoff")
    List<Device> findStaleOnlineDevices(@Param("cutoff") Instant cutoff);

    @Modifying
    @Query("UPDATE Device d SET d.status = 'OFFLINE' WHERE d.status = 'ONLINE' AND d.lastSeenAt < :cutoff")
    int markStaleDevicesOffline(@Param("cutoff") Instant cutoff);

    @Modifying
    @Query("UPDATE Device d SET d.status = 'ONLINE', d.lastSeenAt = :now, " +
           "d.lastLat = :lat, d.lastLng = :lng, d.lastSpeed = :speed " +
           "WHERE d.id = :deviceId")
    int updateDevicePosition(@Param("deviceId") UUID deviceId,
                             @Param("lat") double lat,
                             @Param("lng") double lng,
                             @Param("speed") double speed,
                             @Param("now") Instant now);
}

