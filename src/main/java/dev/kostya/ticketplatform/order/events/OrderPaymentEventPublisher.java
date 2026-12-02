package dev.kostya.ticketplatform.order.events;

import dev.kostya.ticketplatform.common.events.payment.PaymentRequestedEvent;
import dev.kostya.ticketplatform.common.events.payment.RefundRequestedEvent;

public interface OrderPaymentEventPublisher {

    void publishPaymentRequested(PaymentRequestedEvent event);

    void publishRefundRequested(RefundRequestedEvent event);
}
