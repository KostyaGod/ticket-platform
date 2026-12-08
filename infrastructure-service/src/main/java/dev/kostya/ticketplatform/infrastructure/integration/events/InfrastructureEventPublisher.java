package dev.kostya.ticketplatform.infrastructure.integration.events;

import dev.kostya.ticketplatform.common.events.infrastructure.*;

public interface InfrastructureEventPublisher {
    void publishCitySynced(CitySyncedEvent event);
    void publishVenueSynced(VenueSyncedEvent event);
    void publishHallSynced(HallSyncedEvent event);
    void publishEntityDeleted(InfrastructureEntityDeletedEvent event);
    void publishEntityRestored(InfrastructureEntityRestoredEvent event);
}
