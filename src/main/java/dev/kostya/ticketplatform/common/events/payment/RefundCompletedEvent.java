package dev.kostya.ticketplatform.common.events.payment;

import dev.kostya.ticketplatform.common.events.DomainEvent;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record RefundCompletedEvent(
        UUID eventId,
        UUID refundRequestId,
        Long orderId,
        List<Long> orderItemIds,
        BigDecimal refundedAmount,
        boolean succeeded,
        String failureReason,
        Instant occurredAt
) implements DomainEvent {
    public static RefundCompletedEvent succeeded(
            UUID refundRequestId,
            Long orderId,
            List<Long> orderItemIds,
            BigDecimal refundedAmount
    ) {
        return new RefundCompletedEvent(
                UUID.randomUUID(),
                refundRequestId,
                orderId,
                List.copyOf(orderItemIds),
                refundedAmount,
                true,
                null,
                Instant.now()
        );
    }

    public static RefundCompletedEvent failed(
            UUID refundRequestId,
            Long orderId,
            List<Long> orderItemIds,
            BigDecimal requestedAmount,
            String failureReason
    ) {
        return new RefundCompletedEvent(
                UUID.randomUUID(),
                refundRequestId,
                orderId,
                List.copyOf(orderItemIds),
                requestedAmount,
                false,
                failureReason,
                Instant.now()
        );
    }
}
