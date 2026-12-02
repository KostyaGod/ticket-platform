package dev.kostya.ticketplatform.order.integration;

import dev.kostya.ticketplatform.common.enums.PaymentStatus;
import dev.kostya.ticketplatform.payment.repositories.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class LocalPaymentStatusProvider implements PaymentStatusProvider {
    private final PaymentRepository paymentRepository;

    @Override
    public boolean hasSucceededPayment(Long orderId) {
        return paymentRepository.existsByOrderIdAndPaymentStatus( orderId, PaymentStatus.SUCCEEDED );
    }
}
