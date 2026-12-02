package dev.kostya.ticketplatform.order.config;

import dev.kostya.ticketplatform.common.enums.Role;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter @Setter
@ConfigurationProperties(prefix = "booking.hold")
public class HoldProperties {

    private Policy client = new Policy(90, 6);
    private Policy cashier = new Policy(300, 15);

    public Policy resolvePolicy(boolean isCashier) {
        return isCashier ? cashier : client;
    }

    public Policy resolvePolicy(Role role) {
        return role == Role.ROLE_CASHIER ? cashier : client;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Policy {
        private long ttlSeconds;
        private int maxSeats;
    }
}
