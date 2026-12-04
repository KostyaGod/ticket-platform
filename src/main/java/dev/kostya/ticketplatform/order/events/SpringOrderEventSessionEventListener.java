package dev.kostya.ticketplatform.order.events;

import dev.kostya.ticketplatform.common.config.AsyncConfig;
import dev.kostya.ticketplatform.common.events.session.EventSessionUpdatedEvent;
import dev.kostya.ticketplatform.order.services.OrderSessionSnapshotService;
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
public class SpringOrderEventSessionEventListener {
    private final OrderSessionSnapshotService snapshotService;

    @Async(AsyncConfig.DOMAIN_EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onSessionUpdated(EventSessionUpdatedEvent event) {
        log.info("Received EventSessionUpdatedEvent {} for session {}, scheduled={}",
                event.eventId(), event.eventSessionId(), event.scheduled());

        snapshotService.handleSessionUpdated( event );
    }
}
