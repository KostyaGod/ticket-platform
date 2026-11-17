package dev.kostya.ticketplatform.payment.dto.request;

import dev.kostya.ticketplatform.payment.enums.PaymentMethod;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record PaymentCreateRequest(
        @NotNull(message = "Order ID is required")
        @Positive(message = "Order ID must be positive")
        Long orderId,

        @NotNull(message = "Amount is required")
        @Positive(message = "Amount must be positive")
        BigDecimal amount,

        @NotNull(message = "Payment method is required")
        PaymentMethod paymentMethod,

        Boolean simulateFailure
) {
    public PaymentCreateRequest(
            Long orderId,
            BigDecimal amount,
            PaymentMethod paymentMethod
    ) {
        this(
                orderId,
                amount,
                paymentMethod,
                false
        );
    }
}
