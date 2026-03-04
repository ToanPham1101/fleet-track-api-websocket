package com.fleettrack.wsgateway.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fleettrack.common.dto.AlertEvent;
import com.fleettrack.common.dto.PositionEvent;
import com.fleettrack.common.dto.WsMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

/**
 * Subscribes to Redis Pub/Sub channels for position and alert events.
 * Broadcasts received events to connected WebSocket clients via STOMP.
 *
 * This is how cross-instance WebSocket broadcasting works:
 * - fleet-mqtt-ingest publishes position events to Redis Stream
 * - fleet-alerting publishes alert events to Redis Pub/Sub
 * - Each fleet-ws-gateway instance subscribes and pushes to its local WS clients
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RedisToBroadcastService {

    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;

    /**
     * Listener for position events on Redis Stream "fleet:positions".
     * Called from PositionStreamListener.
     */
    public void handlePositionEvent(PositionEvent event) {
        try {
            WsMessage<PositionEvent> message = WsMessage.position(event.getTenantId(), event);

            // Broadcast to all subscribers of this tenant
            messagingTemplate.convertAndSend(
                    "/topic/tenant/" + event.getTenantId() + "/positions",
                    message);

            // Also broadcast to device-specific subscribers
            messagingTemplate.convertAndSend(
                    "/topic/tenant/" + event.getTenantId() +
                            "/device/" + event.getDeviceId() + "/positions",
                    message);

        } catch (Exception e) {
            log.error("Error broadcasting position event: {}", e.getMessage());
        }
    }

    /**
     * Redis Pub/Sub listener for alert events on "fleet:alerts" channel.
     */
    public MessageListener alertMessageListener() {
        return (Message message, byte[] pattern) -> {
            try {
                String json = new String(message.getBody());
                AlertEvent alert = objectMapper.readValue(json, AlertEvent.class);

                WsMessage<AlertEvent> wsMessage = WsMessage.alert(alert.getTenantId(), alert);

                // Broadcast alert to tenant alert channel
                messagingTemplate.convertAndSend(
                        "/topic/tenant/" + alert.getTenantId() + "/alerts",
                        wsMessage);

                log.debug("Broadcast alert {} to tenant {}", alert.getAlertType(), alert.getTenantId());

            } catch (Exception e) {
                log.error("Error processing Redis alert message: {}", e.getMessage());
            }
        };
    }
}

