package dev.kostya.ticketplatform.infrastructure;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = {
        "dev.kostya.ticketplatform.infrastructure",
        "dev.kostya.ticketplatform.common"
})
public class InfrastructureServiceApplication {
    static void main(String[] args) {
        SpringApplication.run(InfrastructureServiceApplication.class, args);
    }
}