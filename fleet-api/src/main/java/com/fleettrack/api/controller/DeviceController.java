package com.fleettrack.api.controller;

import com.fleettrack.api.dto.DeviceRequest;
import com.fleettrack.api.dto.DeviceResponse;
import com.fleettrack.common.exception.ResourceNotFoundException;
import com.fleettrack.common.tenant.TenantContext;
import com.fleettrack.domain.entity.Device;
import com.fleettrack.domain.entity.Tenant;
import com.fleettrack.domain.repository.DeviceRepository;
import com.fleettrack.domain.repository.TenantRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/devices")
@RequiredArgsConstructor
public class DeviceController {

    private final DeviceRepository deviceRepository;
    private final TenantRepository tenantRepository;

    @GetMapping
    public List<DeviceResponse> listDevices() {
        UUID tenantId = TenantContext.requireTenantId();
        return deviceRepository.findByTenantId(tenantId).stream()
                .map(DeviceResponse::from)
                .toList();
    }

    @GetMapping("/{id}")
    public DeviceResponse getDevice(@PathVariable UUID id) {
        UUID tenantId = TenantContext.requireTenantId();
        Device device = deviceRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Device", id));
        return DeviceResponse.from(device);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR')")
    public ResponseEntity<DeviceResponse> createDevice(@Valid @RequestBody DeviceRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Tenant", tenantId));

        Device device = Device.builder()
                .tenant(tenant)
                .deviceSerial(request.deviceSerial())
                .label(request.label())
                .type(request.type() != null ? request.type() : Device.DeviceType.VEHICLE)
                .build();

        device = deviceRepository.save(device);
        return ResponseEntity.status(HttpStatus.CREATED).body(DeviceResponse.from(device));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR')")
    public DeviceResponse updateDevice(@PathVariable UUID id, @Valid @RequestBody DeviceRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        Device device = deviceRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Device", id));

        device.setLabel(request.label());
        if (request.type() != null) device.setType(request.type());
        device = deviceRepository.save(device);

        return DeviceResponse.from(device);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteDevice(@PathVariable UUID id) {
        UUID tenantId = TenantContext.requireTenantId();
        Device device = deviceRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Device", id));
        deviceRepository.delete(device);
        return ResponseEntity.noContent().build();
    }
}

