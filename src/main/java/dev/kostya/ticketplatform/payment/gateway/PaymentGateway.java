package dev.kostya.ticketplatform.payment.gateway;

import dev.kostya.ticketplatform.payment.enums.PaymentMethod;

import java.math.BigDecimal;

public interface PaymentGateway {
    PaymentGatewayResult charge(
            Long orderId,
            BigDecimal amount,
            PaymentMethod method,
            boolean simulateFailure
    );

    PaymentGatewayResult refund(
            String externalTransactionId,
            BigDecimal amount
    );
}
