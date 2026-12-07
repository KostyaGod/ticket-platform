package dev.kostya.ticketplatform.common.events.payment;

import dev.kostya.ticketplatform.common.enums.PaymentMethod;
import dev.kostya.ticketplatform.common.events.DomainEvent;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentRequestedEvent(
        UUID eventId,
        Long orderId,
        String orderNumber,
        BigDecimal amount,
        PaymentMethod paymentMethod,
        boolean simulateFailure,
        Instant occurredAt
) implements DomainEvent {
    public static PaymentRequestedEvent of(
            Long orderId,
            String orderNumber,
            BigDecimal amount,
            PaymentMethod paymentMethod,
            boolean simulateFailure
    ) {
        return new PaymentRequestedEvent(
                UUID.randomUUID(),
                orderId,
                orderNumber,
                amount,
                paymentMethod,
                simulateFailure,
                Instant.now()
        );
    }
}
