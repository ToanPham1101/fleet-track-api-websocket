package com.fleettrack.wsgateway.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * STOMP over WebSocket configuration.
 *
 * Clients connect to /ws and subscribe to:
 *   /topic/tenant/{tenantId}/positions — all device positions for tenant
 *   /topic/tenant/{tenantId}/device/{deviceId}/positions — single device
 *   /topic/tenant/{tenantId}/alerts — alerts for tenant
 *
 * Cross-instance broadcasting is handled via Redis Pub/Sub.
 * Each gateway instance subscribes to Redis channels and forwards
 * to its locally connected STOMP sessions.
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // Clients subscribe to destinations starting with /topic
        registry.enableSimpleBroker("/topic");
        // Messages from clients are routed to @MessageMapping methods
        registry.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns("*")
                .withSockJS();

        // Raw WebSocket endpoint (no SockJS fallback)
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns("*");
    }
}

