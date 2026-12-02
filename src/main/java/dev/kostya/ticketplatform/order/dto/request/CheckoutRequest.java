package dev.kostya.ticketplatform.order.dto.request;

import dev.kostya.ticketplatform.common.enums.PaymentMethod;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.Set;

public record CheckoutRequest(
        @NotNull(message = "Session ID is required")
        @Positive(message = "Session ID must be positive")
        Long sessionId,

        @NotEmpty(message = "At least one ticket ID is required")
        Set<@NotNull @Positive(message = "Ticket ID must be positive") Long> ticketIds,

        @NotNull(message = "Payment method is required")
        PaymentMethod paymentMethod,

        boolean simulatePaymentFailure
) {
}
