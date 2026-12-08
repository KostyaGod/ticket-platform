package dev.kostya.ticketplatform.order;

import dev.kostya.ticketplatform.order.config.HoldProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@EnableConfigurationProperties(HoldProperties.class)
@SpringBootApplication(scanBasePackages = {
        "dev.kostya.ticketplatform.order",
        "dev.kostya.ticketplatform.common"
})
public class OrderServiceApplication {
    static void main(String[] args) {
        SpringApplication.run(OrderServiceApplication.class, args);
    }
}