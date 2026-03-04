package com.fleettrack.security.jwt;

import java.util.UUID;

/**
 * Principal object stored in SecurityContext after JWT authentication.
 */
public record AuthenticatedUser(
        UUID userId,
        UUID tenantId,
        String email,
        String role
) {}

