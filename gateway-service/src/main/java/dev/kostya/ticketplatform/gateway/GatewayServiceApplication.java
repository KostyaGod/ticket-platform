package dev.kostya.ticketplatform.gateway;

import dev.kostya.ticketplatform.gateway.config.GatewayProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(GatewayProperties.class)
public class GatewayServiceApplication {
    static void main(String[] args) {
        SpringApplication.run(GatewayServiceApplication.class, args);
    }
}