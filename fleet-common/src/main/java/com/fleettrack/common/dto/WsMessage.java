package com.fleettrack.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/**
 * WebSocket message sent to connected dashboard clients.
 * Wraps position updates and alerts with a unified envelope.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WsMessage<T> {

    private String type;     // "POSITION", "ALERT", "DEVICE_STATUS"
    private UUID tenantId;
    private Instant timestamp;
    private T payload;

    public static <T> WsMessage<T> position(UUID tenantId, T payload) {
        return WsMessage.<T>builder()
                .type("POSITION")
                .tenantId(tenantId)
                .timestamp(Instant.now())
                .payload(payload)
                .build();
    }

    public static <T> WsMessage<T> alert(UUID tenantId, T payload) {
        return WsMessage.<T>builder()
                .type("ALERT")
                .tenantId(tenantId)
                .timestamp(Instant.now())
                .payload(payload)
                .build();
    }

    public static <T> WsMessage<T> deviceStatus(UUID tenantId, T payload) {
        return WsMessage.<T>builder()
                .type("DEVICE_STATUS")
                .tenantId(tenantId)
                .timestamp(Instant.now())
                .payload(payload)
                .build();
    }
}

