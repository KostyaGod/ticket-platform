package dev.kostya.ticketplatform.payment.dto.response;

import dev.kostya.ticketplatform.payment.entity.Payment;
import dev.kostya.ticketplatform.payment.enums.PaymentMethod;
import dev.kostya.ticketplatform.payment.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentResponse(
        Long id,
        Long orderId,
        BigDecimal amount,
        PaymentMethod paymentMethod,
        PaymentStatus paymentStatus,
        String externalTransactionId,
        String failureReason,
        Instant createdAt,
        Instant updateAt
) {
    public PaymentResponse(Payment payment) {
        this(
                payment.getId(),
                payment.getOrderId(),
                payment.getAmount(),
                payment.getPaymentMethod(),
                payment.getPaymentStatus(),
                payment.getExternalTransactionId(),
                payment.getFailureReason(),
                payment.getCreatedAt(),
                payment.getUpdatedAt()
        );
    }
}
