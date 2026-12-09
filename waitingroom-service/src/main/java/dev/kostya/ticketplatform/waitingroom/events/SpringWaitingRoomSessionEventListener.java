package dev.kostya.ticketplatform.waitingroom.events;

import dev.kostya.ticketplatform.common.config.AsyncConfig;
import dev.kostya.ticketplatform.common.events.session.EventSessionUpdatedEvent;
import dev.kostya.ticketplatform.waitingroom.integration.dto.WaitingRoomSessionInfo;
import dev.kostya.ticketplatform.waitingroom.repositories.WaitingRoomRepository;
import dev.kostya.ticketplatform.waitingroom.services.WaitingRoomSessionMetadataService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.messaging.transport", havingValue = "spring", matchIfMissing = true)
public class SpringWaitingRoomSessionEventListener implements WaitingRoomSessionEventListener {
    private final WaitingRoomSessionMetadataService sessionMetadataService;
    private final WaitingRoomRepository waitingRoomRepository;

    @Override
    @Async(AsyncConfig.DOMAIN_EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onSessionUpdated(EventSessionUpdatedEvent event) {
        WaitingRoomSessionInfo updatedInfo = new WaitingRoomSessionInfo(
                event.eventSessionId(),
                event.organizationId(),
                event.venueId(),
                event.isOpenableForSales(),
                event.salesStartAt(),
                event.salesEndAt(),
                event.occurredAt()
        );

        boolean fresh = sessionMetadataService.applySessionUpdate(updatedInfo);
        if (!fresh) {
            log.debug("Ignoring stale EventSessionUpdatedEvent {} for session {}",
                    event.eventId(), event.eventSessionId());
            return;
        }

        if (!updatedInfo.isSalesOpen(Instant.now())) {
            waitingRoomRepository.closeSession(event.eventSessionId());
            log.info("Closed waiting room for session {} after EventSessionUpdatedEvent {} (deleted={})",
                    event.eventSessionId(), event.eventId(), event.deleted());
        }
    }
}
