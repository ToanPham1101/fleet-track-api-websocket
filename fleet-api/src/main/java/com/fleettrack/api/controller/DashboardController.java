package com.fleettrack.api.controller;

import com.fleettrack.common.tenant.TenantContext;
import com.fleettrack.domain.repository.AlertRepository;
import com.fleettrack.domain.repository.DeviceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

/**
 * Dashboard summary endpoint for the real-time operator console.
 * Returns aggregate counts for online/offline devices and unacknowledged alerts.
 */
@RestController
@RequestMapping("/api/v1/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DeviceRepository deviceRepository;
    private final AlertRepository alertRepository;

    @GetMapping("/summary")
    public Map<String, Object> summary() {
        UUID tenantId = TenantContext.requireTenantId();

        long onlineDevices = deviceRepository.countOnlineByTenantId(tenantId);
        long offlineDevices = deviceRepository.countOfflineByTenantId(tenantId);
        long unacknowledgedAlerts = alertRepository.countByTenantIdAndAcknowledgedFalse(tenantId);

        return Map.of(
                "onlineDevices", onlineDevices,
                "offlineDevices", offlineDevices,
                "totalDevices", onlineDevices + offlineDevices,
                "unacknowledgedAlerts", unacknowledgedAlerts
        );
    }
}

