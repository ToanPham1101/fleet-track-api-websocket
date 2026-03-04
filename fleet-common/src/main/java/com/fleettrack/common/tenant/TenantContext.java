package com.fleettrack.common.tenant;

import java.util.UUID;

/**
 * Thread-local holder for the current tenant context.
 * Populated by JWT filter / MQTT topic parser.
 */
public final class TenantContext {

    private static final ThreadLocal<UUID> CURRENT_TENANT = new ThreadLocal<>();

    private TenantContext() {}

    public static void setTenantId(UUID tenantId) {
        CURRENT_TENANT.set(tenantId);
    }

    public static UUID getTenantId() {
        return CURRENT_TENANT.get();
    }

    public static UUID requireTenantId() {
        UUID id = CURRENT_TENANT.get();
        if (id == null) {
            throw new IllegalStateException("Tenant context not set");
        }
        return id;
    }

    public static void clear() {
        CURRENT_TENANT.remove();
    }
}

