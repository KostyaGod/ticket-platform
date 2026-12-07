package dev.kostya.ticketplatform.waitingroom.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "booking.waiting-room")
public class WaitingRoomProperties {
    private boolean enabled = false;
    private int maxActivePerSession = 200;
    private long admissionTtlSeconds = 600;
    private long promotionIntervalMs = 1500;
    private int cashierQuotaPercent = 50;
    private String tokenSecret = "waiting-room-dev-secret-key-change-in-production-32bytes";
}
