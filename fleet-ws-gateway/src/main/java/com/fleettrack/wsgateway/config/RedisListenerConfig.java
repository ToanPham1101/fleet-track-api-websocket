package com.fleettrack.wsgateway.config;

import com.fleettrack.wsgateway.service.RedisToBroadcastService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/**
 * Configures Redis Pub/Sub listener for alert events.
 * Each ws-gateway instance receives ALL alerts and broadcasts
 * to locally connected WebSocket sessions.
 */
@Configuration
@RequiredArgsConstructor
public class RedisListenerConfig {

    private final RedisToBroadcastService broadcastService;

    @Bean
    public RedisMessageListenerContainer redisMessageListenerContainer(
            RedisConnectionFactory connectionFactory) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(
                broadcastService.alertMessageListener(),
                new ChannelTopic("fleet:alerts"));
        return container;
    }
}

