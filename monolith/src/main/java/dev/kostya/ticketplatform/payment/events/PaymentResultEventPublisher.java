package dev.kostya.ticketplatform.payment.events;

import dev.kostya.ticketplatform.common.events.payment.PaymentCompletedEvent;
import dev.kostya.ticketplatform.common.events.payment.RefundCompletedEvent;

public interface PaymentResultEventPublisher {

    void publishPaymentCompleted(PaymentCompletedEvent event);

    void publishRefundCompleted(RefundCompletedEvent event);
}
