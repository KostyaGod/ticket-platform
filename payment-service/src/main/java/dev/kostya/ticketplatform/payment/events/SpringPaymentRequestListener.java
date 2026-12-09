package dev.kostya.ticketplatform.payment.events;

import dev.kostya.ticketplatform.common.config.AsyncConfig;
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
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.messaging.transport", havingValue = "spring", matchIfMissing = true)
public class SpringPaymentRequestListener {
    private final PaymentService paymentService;
    private final PaymentResultEventPublisher resultEventPublisher;

    @Async(AsyncConfig.DOMAIN_EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onPaymentRequested(PaymentRequestedEvent event) {
        log.info("Processing PaymentRequestedEvent {} for order {}", event.eventId(), event.orderId());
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
                        PaymentCompletedEvent.succeeded( event.orderId(), response.id() )
                );
            } else {
                String reason = response.failureReason() != null
                        ? response.failureReason()
                        : "Payment was declined";
                resultEventPublisher.publishPaymentCompleted(
                        PaymentCompletedEvent.failure( event.orderId(), response.id(), reason )
                );
            }
        } catch (Exception ex) {
            log.error("Unexpected error processing payment for order {}: {}",
                    event.orderId(), ex.getMessage(), ex);
            resultEventPublisher.publishPaymentCompleted(
                    PaymentCompletedEvent.failure( event.orderId(), null, ex.getMessage() )
            );
        }
    }

    @Async(AsyncConfig.DOMAIN_EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onRefundRequested(RefundRequestedEvent event) {
        log.info("Processing RefundRequestedEvent {} for order {}, items {}",
                event.eventId(), event.orderId(), event.orderItemIds());
        try {
            paymentService.refundOrderPayment( event.eventId(), event.orderId(), event.refundAmount() );

            resultEventPublisher.publishRefundCompleted(
                    RefundCompletedEvent.succeeded(
                            event.eventId(),
                            event.orderId(),
                            event.orderItemIds(),
                            event.refundAmount()
                    )
            );
        } catch (Exception ex) {
            log.warn("Refund failed for order {}, items {}: {}",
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
