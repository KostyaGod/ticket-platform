package dev.kostya.ticketplatform.order.events;

import dev.kostya.ticketplatform.common.config.AsyncConfig;
import dev.kostya.ticketplatform.common.events.payment.PaymentCompletedEvent;
import dev.kostya.ticketplatform.common.events.payment.RefundCompletedEvent;
import dev.kostya.ticketplatform.order.repositories.SeatHoldRepository;
import dev.kostya.ticketplatform.order.services.OrderPaymentCallbackService;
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
public class SpringOrderPaymentResultListener {
    private final OrderPaymentCallbackService callbackService;
    private final SeatHoldRepository seatHoldRepository;

    @Async(AsyncConfig.DOMAIN_EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onPaymentCompleted(PaymentCompletedEvent event) {
        log.info("Received PaymentCompletedEvent {} for order {}, succeeded={}",
                event.eventId(), event.orderId(), event.succeeded());

        if (event.succeeded()) {
            callbackService.handlePaymentSucceeded( event.orderId() )
                    .ifPresent( this::releaseHoldsBestEffort );
        } else {
            callbackService.handlePaymentFailed( event.orderId(), event.failureReason() );
        }
    }

    @Async(AsyncConfig.DOMAIN_EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onRefundCompleted(RefundCompletedEvent event) {
        log.info("Received RefundCompletedEvent {} for order {}, succeeded={}",
                event.eventId(), event.orderId(), event.succeeded());

        if (event.succeeded()) {
            callbackService.handleRefundSucceeded( event.orderId(), event.orderItemIds() );
        } else {
            callbackService.handleRefundFailed(
                    event.orderId(),
                    event.orderItemIds(),
                    event.failureReason()
            );
        }
    }

    private void releaseHoldsBestEffort(OrderPaymentCallbackService.HoldReleaseDate holdData) {
        if (holdData.sessionId() == null || holdData.holdOwnerId() == null || holdData.ticketIds().isEmpty()) {
            return;
        }

        try {
            seatHoldRepository.releaseTickets(
                    holdData.sessionId(),
                    holdData.holdOwnerId(),
                    holdData.ticketIds()
            );
        } catch (Exception ex) {
            log.warn("Failed to release Redis holds after async payment for user {} on session {}",
                    holdData.holdOwnerId(), holdData.sessionId(), ex);
        }
    }
}
