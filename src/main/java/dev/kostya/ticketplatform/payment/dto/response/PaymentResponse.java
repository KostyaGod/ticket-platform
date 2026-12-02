package dev.kostya.ticketplatform.payment.dto.response;

import dev.kostya.ticketplatform.common.dto.base.EntityAuditMetadata;
import dev.kostya.ticketplatform.payment.entity.Payment;
import dev.kostya.ticketplatform.common.enums.PaymentMethod;
import dev.kostya.ticketplatform.common.enums.PaymentStatus;

import java.math.BigDecimal;

public record PaymentResponse(
        Long id,
        Long orderId,
        BigDecimal amount,
        BigDecimal refundedAmount,
        PaymentMethod paymentMethod,
        PaymentStatus paymentStatus,
        String externalTransactionId,
        String failureReason,
        EntityAuditMetadata<Payment> auditMetadata
) {
    public PaymentResponse(Payment payment) {
        this(
                payment.getId(),
                payment.getOrderId(),
                payment.getAmount(),
                payment.getRefundedAmount(),
                payment.getPaymentMethod(),
                payment.getPaymentStatus(),
                payment.getExternalTransactionId(),
                payment.getFailureReason(),
                new EntityAuditMetadata<>(payment)
        );
    }
}
