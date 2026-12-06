package dev.kostya.ticketplatform.order.events;

import dev.kostya.ticketplatform.common.config.RabbitConfig;
import dev.kostya.ticketplatform.common.events.payment.PaymentCompletedEvent;
import dev.kostya.ticketplatform.common.events.payment.RefundCompletedEvent;
import dev.kostya.ticketplatform.order.repositories.SeatHoldRepository;
import dev.kostya.ticketplatform.order.services.OrderPaymentCallbackService;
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
@RabbitListener(queues = RabbitConfig.ORDER_PAYMENT_RESULTS_QUEUE)
public class RabbitOrderPaymentResultListener {
    private final OrderPaymentCallbackService callbackService;
    private final SeatHoldRepository seatHoldRepository;

    @RabbitHandler
    public void onPaymentCompleted(PaymentCompletedEvent event) {
        log.info("Received PaymentCompletedEvent {} via RabbitMQ for order {}, succeeded={}",
                event.eventId(), event.orderId(), event.succeeded());

        if (event.succeeded()) {
            callbackService.handlePaymentSucceeded( event.orderId() )
                    .ifPresent( this::releaseHoldsBestEffort );
        } else {
            callbackService.handlePaymentFailed( event.orderId(), event.failureReason() );
        }
    }

    @RabbitHandler
    public void onRefundCompleted(RefundCompletedEvent event) {
        log.info("Received RefundCompletedEvent {} via RabbitMQ for order {}, succeeded={}",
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
        if (holdData.sessionId() == null
                || holdData.holdOwnerId() == null
                || holdData.ticketIds().isEmpty()
        ) {
            return;
        }

        try {
            seatHoldRepository.releaseTickets(
                    holdData.sessionId(),
                    holdData.holdOwnerId(),
                    holdData.ticketIds()
            );
        } catch (Exception ex) {
            log.warn("Failed to release Redis holds after RabbitMQ payment for user {} on session {}",
                    holdData.holdOwnerId(), holdData.sessionId(), ex);
        }
    }
}
