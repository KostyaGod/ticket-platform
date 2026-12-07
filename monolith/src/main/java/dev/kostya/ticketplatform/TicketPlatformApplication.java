package dev.kostya.ticketplatform;

import dev.kostya.ticketplatform.auth.config.JwtProperties;
import dev.kostya.ticketplatform.order.config.HoldProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@EnableConfigurationProperties({JwtProperties.class, HoldProperties.class})
@SpringBootApplication
public class TicketPlatformApplication {

    static void main(String[] args) {
        SpringApplication.run(TicketPlatformApplication.class, args);
    }

}
