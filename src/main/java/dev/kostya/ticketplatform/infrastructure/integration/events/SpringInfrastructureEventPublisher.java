package dev.kostya.ticketplatform.infrastructure.integration.events;

import dev.kostya.ticketplatform.common.events.infrastructure.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.messaging.transport", havingValue = "spring", matchIfMissing = true)
public class SpringInfrastructureEventPublisher implements InfrastructureEventPublisher {
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public void publishCitySynced(CitySyncedEvent event) {
        eventPublisher.publishEvent(event);
    }

    @Override
    public void publishVenueSynced(VenueSyncedEvent event) {
        eventPublisher.publishEvent(event);
    }

    @Override
    public void publishHallSynced(HallSyncedEvent event) {
        eventPublisher.publishEvent(event);
    }

    @Override
    public void publishEntityDeleted(InfrastructureEntityDeletedEvent event) {
        eventPublisher.publishEvent(event);
    }

    @Override
    public void publishEntityRestored(InfrastructureEntityRestoredEvent event) {
        eventPublisher.publishEvent(event);
    }
}
