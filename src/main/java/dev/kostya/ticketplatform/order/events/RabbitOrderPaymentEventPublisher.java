package dev.kostya.ticketplatform.order.events;

import dev.kostya.ticketplatform.common.config.RabbitConfig;
import dev.kostya.ticketplatform.common.events.payment.PaymentRequestedEvent;
import dev.kostya.ticketplatform.common.events.payment.RefundRequestedEvent;
import dev.kostya.ticketplatform.common.messaging.RabbitEventSender;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.messaging.transport", havingValue = "rabbit")
public class RabbitOrderPaymentEventPublisher implements OrderPaymentEventPublisher {

    private final RabbitEventSender eventSender;

    @Override
    public void publishPaymentRequested(PaymentRequestedEvent event) {
        eventSender.sendAfterCommit(RabbitConfig.RK_PAYMENT_REQUESTED, event);
    }

    @Override
    public void publishRefundRequested(RefundRequestedEvent event) {
        eventSender.sendAfterCommit(RabbitConfig.RK_PAYMENT_REFUND_REQUESTED, event);
    }
}