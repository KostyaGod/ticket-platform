package dev.kostya.ticketplatform.waitingroom.events;

import dev.kostya.ticketplatform.common.config.AsyncConfig;
import dev.kostya.ticketplatform.common.events.order.OrderPaidEvent;
import dev.kostya.ticketplatform.waitingroom.config.WaitingRoomProperties;
import dev.kostya.ticketplatform.waitingroom.repositories.WaitingRoomRepository;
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
public class SpringWaitingRoomOrderEventListener {
    private final WaitingRoomProperties properties;
    private final WaitingRoomRepository waitingRoomRepository;

    @Async(AsyncConfig.DOMAIN_EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onOrderPaid(OrderPaidEvent event) {
        if (!properties.isEnabled()) {
            return;
        }

        if (event.cashierId() != null
                || event.userId() == null
                || event.sessionId() == null) {
            return;
        }

        try {
            waitingRoomRepository.releaseActiveSlot(event.sessionId(), event.userId());
            log.debug("Released waiting room slot for client {} on session {} after order {} was paid",
                    event.userId(), event.sessionId(), event.orderId());
        } catch (Exception ex) {
            log.warn("Failed to release waiting room slot for user {} on session {} after order {}: {}",
                    event.userId(), event.sessionId(), event.orderId(), ex.getMessage(), ex);
        }
    }
}
