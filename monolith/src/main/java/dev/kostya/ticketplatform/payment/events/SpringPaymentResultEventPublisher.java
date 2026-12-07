package dev.kostya.ticketplatform.payment.events;

import dev.kostya.ticketplatform.common.events.payment.PaymentCompletedEvent;
import dev.kostya.ticketplatform.common.events.payment.RefundCompletedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.messaging.transport", havingValue = "spring", matchIfMissing = true)
public class SpringPaymentResultEventPublisher implements PaymentResultEventPublisher {
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public void publishPaymentCompleted(PaymentCompletedEvent event) {
        eventPublisher.publishEvent(event);
    }

    @Override
    public void publishRefundCompleted(RefundCompletedEvent event) {
        eventPublisher.publishEvent(event);
    }
}
