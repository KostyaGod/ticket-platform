package dev.kostya.ticketplatform.common.events.payment;

import dev.kostya.ticketplatform.common.events.DomainEvent;

import java.time.Instant;
import java.util.UUID;

public record PaymentCompletedEvent(
        UUID eventId,
        Long orderId,
        Long paymentId,
        boolean succeeded,
        String failureReason,
        Instant occurredAt
) implements DomainEvent {
    public static PaymentCompletedEvent succeeded(Long orderId, Long paymentId) {
        return new PaymentCompletedEvent(
                UUID.randomUUID(),
                orderId,
                paymentId,
                true,
                null,
                Instant.now()
        );
    }

    public static PaymentCompletedEvent failure(Long orderId, Long paymentId, String failureReason) {
        return new PaymentCompletedEvent(
                UUID.randomUUID(),
                orderId,
                paymentId,
                false,
                failureReason,
                Instant.now()
        );
    }
}
