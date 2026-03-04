package com.fleettrack.domain.repository;

import com.fleettrack.domain.entity.Alert;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface AlertRepository extends JpaRepository<Alert, UUID> {

    Page<Alert> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);

    Page<Alert> findByTenantIdAndAlertTypeOrderByCreatedAtDesc(
            UUID tenantId, Alert.AlertType alertType, Pageable pageable);

    Optional<Alert> findByIdAndTenantId(UUID id, UUID tenantId);

    long countByTenantIdAndAcknowledgedFalse(UUID tenantId);

    /**
     * Check if an alert of the same type was recently created for this device/geofence.
     * Used for cooldown suppression.
     */
    @Query("""
            SELECT COUNT(a) > 0 FROM Alert a
            WHERE a.deviceId = :deviceId
              AND a.geofenceId = :geofenceId
              AND a.alertType = :alertType
              AND a.createdAt > :since
            """)
    boolean existsRecentAlert(
            @Param("deviceId") UUID deviceId,
            @Param("geofenceId") UUID geofenceId,
            @Param("alertType") Alert.AlertType alertType,
            @Param("since") Instant since);
}

