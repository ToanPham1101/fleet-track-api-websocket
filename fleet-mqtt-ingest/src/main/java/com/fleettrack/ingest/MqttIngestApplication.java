package com.fleettrack.ingest;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = "com.fleettrack")
@EntityScan("com.fleettrack.domain.entity")
@EnableJpaRepositories("com.fleettrack.domain.repository")
@EnableScheduling
public class MqttIngestApplication {

    public static void main(String[] args) {
        SpringApplication.run(MqttIngestApplication.class, args);
    }
}

