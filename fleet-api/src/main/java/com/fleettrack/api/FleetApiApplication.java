package com.fleettrack.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication(scanBasePackages = "com.fleettrack")
@EntityScan("com.fleettrack.domain.entity")
@EnableJpaRepositories("com.fleettrack.domain.repository")
public class FleetApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(FleetApiApplication.class, args);
    }
}

