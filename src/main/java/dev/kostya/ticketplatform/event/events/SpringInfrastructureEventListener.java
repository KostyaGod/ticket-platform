package dev.kostya.ticketplatform.event.events;

import dev.kostya.ticketplatform.common.config.AsyncConfig;
import dev.kostya.ticketplatform.common.events.infrastructure.*;
import dev.kostya.ticketplatform.event.services.InfrastructureSnapshotService;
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
public class SpringInfrastructureEventListener {
    private final InfrastructureSnapshotService snapshotService;

    @Async(AsyncConfig.DOMAIN_EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onCitySynced(CitySyncedEvent event) {
        snapshotService.upsertCitySnapshot(event);
    }

    @Async(AsyncConfig.DOMAIN_EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onVenueSynced(VenueSyncedEvent event) {
        snapshotService.upsertVenueSnapshot(event);
    }

    @Async(AsyncConfig.DOMAIN_EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onHallSynced(HallSyncedEvent event) {
        snapshotService.upsertHallSnapshot(event);
    }

    @Async(AsyncConfig.DOMAIN_EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onEntityDeleted(InfrastructureEntityDeletedEvent event) {
        snapshotService.handleEntityDeleted(event);
    }

    @Async(AsyncConfig.DOMAIN_EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onEntityRestored(InfrastructureEntityRestoredEvent event) {
        snapshotService.handleEntityRestored(event);
    }
}
