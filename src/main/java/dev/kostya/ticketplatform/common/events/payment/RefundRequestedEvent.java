package dev.kostya.ticketplatform.common.events.payment;

import dev.kostya.ticketplatform.common.events.DomainEvent;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record RefundRequestedEvent(
        UUID eventId,
        Long orderId,
        List<Long> orderItemIds,
        BigDecimal refundAmount,
        Instant occurredAt
) implements DomainEvent {
    public static RefundRequestedEvent of(
            Long orderId,
            List<Long> orderItemIds,
            BigDecimal refundAmount
    ) {
        return new RefundRequestedEvent(
                UUID.randomUUID(),
                orderId,
                List.copyOf(orderItemIds),
                refundAmount,
                Instant.now()
        );
    }
}
