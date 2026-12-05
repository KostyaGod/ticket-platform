package dev.kostya.ticketplatform.common.events.order;

import java.time.Instant;
import java.util.UUID;

public record OrderPaidEvent(
        UUID eventId,
        Long orderId,
        Long sessionId,
        Long userId,
        Long cashierId,
        Instant occurredAt
) {
    public static OrderPaidEvent of(
            Long orderId,
            Long sessionId,
            Long userId,
            Long cashierId
    ) {
        return new OrderPaidEvent(
                UUID.randomUUID(),
                orderId,
                sessionId,
                userId,
                cashierId,
                Instant.now()
        );
    }
}
