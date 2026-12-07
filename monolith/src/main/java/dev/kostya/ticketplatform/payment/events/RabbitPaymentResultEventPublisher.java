package dev.kostya.ticketplatform.payment.events;

import dev.kostya.ticketplatform.common.config.RabbitConfig;
import dev.kostya.ticketplatform.common.events.payment.PaymentCompletedEvent;
import dev.kostya.ticketplatform.common.events.payment.RefundCompletedEvent;
import dev.kostya.ticketplatform.common.messaging.RabbitEventSender;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.messaging.transport", havingValue = "rabbit")
public class RabbitPaymentResultEventPublisher implements PaymentResultEventPublisher {

    private final RabbitEventSender eventSender;

    @Override
    public void publishPaymentCompleted(PaymentCompletedEvent event) {
        eventSender.sendAfterCommit(RabbitConfig.RK_PAYMENT_COMPLETED, event);
    }

    @Override
    public void publishRefundCompleted(RefundCompletedEvent event) {
        eventSender.sendAfterCommit(RabbitConfig.RK_PAYMENT_REFUND_COMPLETED, event);
    }
}