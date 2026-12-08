package dev.kostya.ticketplatform.event;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = {
        "dev.kostya.ticketplatform.event",
        "dev.kostya.ticketplatform.common"
})
public class EventServiceApplication {
    static void main(String[] args) {
        SpringApplication.run(EventServiceApplication.class, args);
    }
}