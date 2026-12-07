package dev.kostya.ticketplatform.order.events;

import dev.kostya.ticketplatform.common.events.payment.PaymentRequestedEvent;
import dev.kostya.ticketplatform.common.events.payment.RefundRequestedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.messaging.transport", havingValue = "spring", matchIfMissing = true)
public class SpringOrderPaymentEventPublisher implements OrderPaymentEventPublisher {
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public void publishPaymentRequested(PaymentRequestedEvent event) {
        eventPublisher.publishEvent(event);
    }

    @Override
    public void publishRefundRequested(RefundRequestedEvent event) {
        eventPublisher.publishEvent(event);
    }
}
