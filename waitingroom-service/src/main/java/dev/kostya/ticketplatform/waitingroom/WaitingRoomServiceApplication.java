package dev.kostya.ticketplatform.waitingroom;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = {
        "dev.kostya.ticketplatform.waitingroom",
        "dev.kostya.ticketplatform.common"
})
public class WaitingRoomServiceApplication {
    static void main(String[] args) {
        SpringApplication.run(WaitingRoomServiceApplication.class, args);
    }
}