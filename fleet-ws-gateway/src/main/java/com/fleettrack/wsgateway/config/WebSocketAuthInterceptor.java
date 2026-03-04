package com.fleettrack.wsgateway.config;

import com.fleettrack.security.jwt.JwtTokenProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import java.util.List;
import java.util.UUID;

/**
 * Intercepts STOMP CONNECT and SUBSCRIBE frames to:
 * 1. Authenticate via JWT token in headers
 * 2. Validate tenant access on subscription (tenant isolation)
 */
@Slf4j
@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
@Order(Ordered.HIGHEST_PRECEDENCE + 99)
public class WebSocketAuthInterceptor implements WebSocketMessageBrokerConfigurer {

    private final JwtTokenProvider tokenProvider;

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {

            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                StompHeaderAccessor accessor = MessageHeaderAccessor
                        .getAccessor(message, StompHeaderAccessor.class);

                if (accessor == null) return message;

                if (StompCommand.CONNECT.equals(accessor.getCommand())) {
                    handleConnect(accessor);
                } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
                    handleSubscribe(accessor);
                }

                return message;
            }
        });
    }

    private void handleConnect(StompHeaderAccessor accessor) {
        String token = accessor.getFirstNativeHeader("Authorization");
        if (token != null && token.startsWith("Bearer ")) {
            token = token.substring(7);
        }

        if (token == null || !tokenProvider.validateToken(token)) {
            throw new SecurityException("Invalid or missing JWT token");
        }

        UUID userId = tokenProvider.getUserId(token);
        UUID tenantId = tokenProvider.getTenantId(token);
        String role = tokenProvider.getRole(token);

        var authorities = List.of(new SimpleGrantedAuthority("ROLE_" + role));
        var auth = new UsernamePasswordAuthenticationToken(
                new WsPrincipal(userId, tenantId, role), null, authorities);
        accessor.setUser(auth);

        log.debug("WebSocket CONNECT authenticated: user={}, tenant={}", userId, tenantId);
    }

    private void handleSubscribe(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        if (destination == null) return;

        // Extract tenantId from subscription destination
        // Expected: /topic/tenant/{tenantId}/...
        if (destination.startsWith("/topic/tenant/")) {
            String[] parts = destination.split("/");
            if (parts.length >= 4) {
                String destTenantId = parts[3];

                // Verify the subscribing user belongs to this tenant
                if (accessor.getUser() instanceof UsernamePasswordAuthenticationToken auth
                        && auth.getPrincipal() instanceof WsPrincipal principal) {
                    if (!principal.tenantId().toString().equals(destTenantId)) {
                        log.warn("Tenant mismatch: user tenant={}, subscription tenant={}",
                                principal.tenantId(), destTenantId);
                        throw new SecurityException("Cannot subscribe to another tenant's data");
                    }
                }
            }
        }
    }

    /**
     * Principal stored in WebSocket session after authentication.
     */
    public record WsPrincipal(UUID userId, UUID tenantId, String role) {}
}

