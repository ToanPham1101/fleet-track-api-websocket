package com.fleettrack.domain.repository;

import com.fleettrack.domain.entity.DevicePosition;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface DevicePositionRepository extends JpaRepository<DevicePosition, Long> {

    /**
     * Trip replay: paginated positions for a device within a time range.
     */
    Page<DevicePosition> findByDeviceIdAndRecordedAtBetweenOrderByRecordedAtAsc(
            UUID deviceId, Instant from, Instant to, Pageable pageable);

    /**
     * Trip replay with spatial bounding box filter (PostGIS).
     */
    @Query(value = """
            SELECT dp.* FROM device_positions dp
            WHERE dp.device_id = :deviceId
              AND dp.tenant_id = :tenantId
              AND dp.recorded_at BETWEEN :from AND :to
              AND ST_Intersects(dp.location,
                    ST_MakeEnvelope(:minLng, :minLat, :maxLng, :maxLat, 4326))
            ORDER BY dp.recorded_at ASC
            """, nativeQuery = true)
    Page<DevicePosition> findByDeviceInBbox(
            @Param("deviceId") UUID deviceId,
            @Param("tenantId") UUID tenantId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("minLng") double minLng,
            @Param("minLat") double minLat,
            @Param("maxLng") double maxLng,
            @Param("maxLat") double maxLat,
            Pageable pageable);

    /**
     * Count positions for a device (useful for dashboard stats).
     */
    long countByDeviceIdAndRecordedAtAfter(UUID deviceId, Instant after);
}

