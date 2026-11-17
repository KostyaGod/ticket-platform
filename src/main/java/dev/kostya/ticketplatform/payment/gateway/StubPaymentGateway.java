package dev.kostya.ticketplatform.payment.gateway;

import dev.kostya.ticketplatform.payment.enums.PaymentMethod;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

@Component
public class StubPaymentGateway implements PaymentGateway {

    @Override
    public PaymentGatewayResult charge(
            Long orderId,
            BigDecimal amount,
            PaymentMethod method,
            boolean simulateFailure
    ) {
        if (method == PaymentMethod.CASH) {
            return PaymentGatewayResult.success("CASH-" + UUID.randomUUID());
        }

        if (simulateFailure) {
            return PaymentGatewayResult.failure("Payment declined by stub gateway");
        }

        return PaymentGatewayResult.success("STUB-TX-" + UUID.randomUUID());
    }

    @Override
    public PaymentGatewayResult refund(
            String externalTransactionId,
            BigDecimal amount
    ) {
        return PaymentGatewayResult.success("REFUND-" + UUID.randomUUID());
    }
}
