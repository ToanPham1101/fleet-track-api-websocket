package com.fleettrack.api.controller;

import com.fleettrack.common.exception.ResourceNotFoundException;
import com.fleettrack.common.tenant.TenantContext;
import com.fleettrack.domain.entity.Alert;
import com.fleettrack.domain.repository.AlertRepository;
import com.fleettrack.security.jwt.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/alerts")
@RequiredArgsConstructor
public class AlertController {

    private final AlertRepository alertRepository;

    @GetMapping
    public Page<Alert> listAlerts(
            @RequestParam(required = false) Alert.AlertType type,
            @PageableDefault(size = 20) Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        if (type != null) {
            return alertRepository.findByTenantIdAndAlertTypeOrderByCreatedAtDesc(
                    tenantId, type, pageable);
        }
        return alertRepository.findByTenantIdOrderByCreatedAtDesc(tenantId, pageable);
    }

    @PutMapping("/{id}/acknowledge")
    public ResponseEntity<Alert> acknowledgeAlert(
            @PathVariable UUID id,
            @AuthenticationPrincipal AuthenticatedUser user) {
        UUID tenantId = TenantContext.requireTenantId();
        Alert alert = alertRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Alert", id));

        alert.setAcknowledged(true);
        alert.setAcknowledgedBy(user.userId());
        alert.setAcknowledgedAt(Instant.now());
        alertRepository.save(alert);

        return ResponseEntity.ok(alert);
    }
}

