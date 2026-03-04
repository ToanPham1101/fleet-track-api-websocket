package com.fleettrack.common.exception;

/**
 * Thrown when a requested resource is not found.
 * Mapped to HTTP 404 by GlobalExceptionHandler in fleet-api.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String resource, Object id) {
        super(String.format("%s not found with id: %s", resource, id));
    }
}

