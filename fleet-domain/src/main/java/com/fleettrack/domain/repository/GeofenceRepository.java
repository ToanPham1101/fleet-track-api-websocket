package com.fleettrack.domain.repository;

import com.fleettrack.domain.entity.Geofence;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface GeofenceRepository extends JpaRepository<Geofence, UUID> {

    List<Geofence> findByTenantIdAndActiveTrue(UUID tenantId);

    /**
     * Find active geofences for a tenant that are within 5km of a given point.
     * This pre-filters using ST_DWithin on geography to limit geofence evaluation scope.
     */
    @Query(value = """
            SELECT g.* FROM geofences g
            WHERE g.tenant_id = :tenantId
              AND g.active = TRUE
              AND ST_DWithin(
                    g.boundary::geography,
                    ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography,
                    :radiusMeters)
            """, nativeQuery = true)
    List<Geofence> findNearbyActiveGeofences(
            @Param("tenantId") UUID tenantId,
            @Param("lat") double lat,
            @Param("lng") double lng,
            @Param("radiusMeters") double radiusMeters);
}

