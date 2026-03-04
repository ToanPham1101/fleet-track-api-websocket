package com.fleettrack.ingest.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "fleet.mqtt")
@Getter
@Setter
public class MqttProperties {

    private String brokerUrl = "tcp://localhost:1883";
    private String clientId = "fleet-ingest-1";
    private String username;
    private String password;

    /**
     * Shared subscription topic.
     * $share/ingest-group/ enables load balancing across multiple ingest instances.
     */
    private String topicPattern = "$share/ingest-group/fleet/+/device/+/telemetry";

    private int qos = 1;
    private boolean cleanSession = true;
    private int connectionTimeout = 30;
    private int keepAliveInterval = 60;
    private boolean automaticReconnect = true;

    /**
     * Max age of a telemetry message (ms). Reject if device timestamp
     * is older than this relative to server time.
     */
    private long maxTimestampDriftMs = 30_000;

    /**
     * Batch size for DB inserts before flushing.
     */
    private int batchSize = 500;

    /**
     * Max time (ms) to hold a batch before flushing, even if not full.
     */
    private long batchFlushIntervalMs = 1000;
}

