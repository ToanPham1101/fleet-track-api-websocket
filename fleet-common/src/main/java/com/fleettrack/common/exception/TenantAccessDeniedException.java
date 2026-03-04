package com.fleettrack.common.exception;

/**
 * Thrown when a user attempts to access data from another tenant.
 * Mapped to HTTP 403 by GlobalExceptionHandler in fleet-api.
 */
public class TenantAccessDeniedException extends RuntimeException {

    public TenantAccessDeniedException() {
        super("Access denied: tenant mismatch");
    }
}

