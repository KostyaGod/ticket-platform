package dev.kostya.ticketplatform.payment.events;

import dev.kostya.ticketplatform.common.config.RabbitConfig;
import dev.kostya.ticketplatform.common.enums.PaymentStatus;
import dev.kostya.ticketplatform.common.events.payment.PaymentCompletedEvent;
import dev.kostya.ticketplatform.common.events.payment.PaymentRequestedEvent;
import dev.kostya.ticketplatform.common.events.payment.RefundCompletedEvent;
import dev.kostya.ticketplatform.common.events.payment.RefundRequestedEvent;
import dev.kostya.ticketplatform.payment.dto.request.PaymentCreateRequest;
import dev.kostya.ticketplatform.payment.dto.response.PaymentResponse;
import dev.kostya.ticketplatform.payment.services.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.messaging.transport", havingValue = "rabbit")
@RabbitListener(queues = RabbitConfig.PAYMENT_REQUESTS_QUEUE)
public class RabbitPaymentRequestListener {
    private final PaymentService paymentService;
    private final PaymentResultEventPublisher resultEventPublisher;

    @RabbitHandler
    public void onPaymentRequested(PaymentRequestedEvent event) {
        log.info("Processing PaymentRequestedEvent {} via RabbitMQ for order {}",
                event.eventId(), event.orderId());
        try {
            PaymentResponse response = paymentService.processPayment(
                    new PaymentCreateRequest(
                            event.orderId(),
                            event.amount(),
                            event.paymentMethod(),
                            event.simulateFailure()
                    )
            );
            if (isPaidStatus(response.paymentStatus())) {
                resultEventPublisher.publishPaymentCompleted(
                        PaymentCompletedEvent.succeeded(event.orderId(), response.id())
                );
            } else {
                String reason = response.failureReason() != null
                        ? response.failureReason()
                        : "Payment was declined";
                resultEventPublisher.publishPaymentCompleted(
                        PaymentCompletedEvent.failure(event.orderId(), response.id(), reason)
                );
            }
        } catch (Exception ex) {
            log.error("Unexpected error processing payment via RabbitMQ for order {}: {}",
                    event.orderId(), ex.getMessage(), ex);
            resultEventPublisher.publishPaymentCompleted(
                    PaymentCompletedEvent.failure(event.orderId(), null, ex.getMessage())
            );
        }
    }

    @RabbitHandler
    public void onRefundRequested(RefundRequestedEvent event) {
        log.info("Processing RefundRequestedEvent {} via RabbitMQ for order {}, items {}",
                event.eventId(), event.orderId(), event.orderItemIds());
        try {
            paymentService.refundOrderPayment(event.eventId(), event.orderId(), event.refundAmount());
            resultEventPublisher.publishRefundCompleted(
                    RefundCompletedEvent.succeeded(
                            event.eventId(),
                            event.orderId(),
                            event.orderItemIds(),
                            event.refundAmount()
                    )
            );
        } catch (Exception ex) {
            log.warn("Refund failed via RabbitMQ for order {}, items {}: {}",
                    event.orderId(), event.orderItemIds(), ex.getMessage());
            resultEventPublisher.publishRefundCompleted(
                    RefundCompletedEvent.failed(
                            event.eventId(),
                            event.orderId(),
                            event.orderItemIds(),
                            event.refundAmount(),
                            ex.getMessage()
                    )
            );
        }
    }

    private boolean isPaidStatus(PaymentStatus status) {
        return status == PaymentStatus.SUCCEEDED
                || status == PaymentStatus.PARTIALLY_REFUNDED
                || status == PaymentStatus.REFUNDED;
    }
}