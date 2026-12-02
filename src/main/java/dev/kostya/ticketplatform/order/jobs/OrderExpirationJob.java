package dev.kostya.ticketplatform.order.jobs;

import dev.kostya.ticketplatform.order.enums.OrderStatus;
import dev.kostya.ticketplatform.order.integration.PaymentStatusProvider;
import dev.kostya.ticketplatform.order.repositories.OrderRepository;
import dev.kostya.ticketplatform.order.services.OrderPaymentCallbackService;
import dev.kostya.ticketplatform.order.services.OrderTransactionHelper;
import dev.kostya.ticketplatform.payment.dto.response.PaymentResponse;
import dev.kostya.ticketplatform.payment.services.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderExpirationJob {
    private static final int BATCH_SIZE = 50;

    private final OrderRepository orderRepository;
    private final OrderPaymentCallbackService callbackService;
    private final PaymentStatusProvider paymentStatusProvider;

    @Scheduled(fixedDelayString = "${booking.order.expiration-check-delay-ms:30000}")
    public void processExpiredPendingOrders() {
        List<Long> expiredOrderIds = orderRepository.findExpiredOrdersIds(
                OrderStatus.PENDING_PAYMENT,
                Instant.now(),
                PageRequest.of(0, BATCH_SIZE)
        );

        if (expiredOrderIds.isEmpty()) {
            return;
        }

        log.info("Found {} expired PENDING_PAYMENT orders to reconcile", expiredOrderIds.size());

        for (Long orderId : expiredOrderIds) {
            reconcileSingleOrder( orderId );
        }
    }

    private void reconcileSingleOrder(Long orderId) {
        try {
            if (paymentStatusProvider.hasSucceededPayment( orderId )) {
                callbackService.handlePaymentSucceeded( orderId );
                log.warn("Recovered order {} to PAID after finding SUCCEEDED payment", orderId);
            } else {
                callbackService.expirePendingOrder( orderId );
                log.info("Expired unpaid order {} and released reserved tickets", orderId);
            }
        } catch (Exception ex) {
            log.error("Failed to reconcile expired order {}: {}", orderId, ex.getMessage(), ex);
        }
    }
}
