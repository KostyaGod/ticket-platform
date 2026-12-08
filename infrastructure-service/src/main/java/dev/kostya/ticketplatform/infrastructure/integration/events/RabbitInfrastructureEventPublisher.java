package dev.kostya.ticketplatform.infrastructure.integration.events;

import dev.kostya.ticketplatform.common.config.RabbitConfig;
import dev.kostya.ticketplatform.common.events.infrastructure.*;
import dev.kostya.ticketplatform.common.messaging.RabbitEventSender;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.messaging.transport", havingValue = "rabbit")
public class RabbitInfrastructureEventPublisher implements InfrastructureEventPublisher {
    private final RabbitEventSender eventSender;


    @Override
    public void publishCitySynced(CitySyncedEvent event) {
        eventSender.sendAfterCommit(RabbitConfig.RK_INFRA_CITY_SYNCED, event);
    }

    @Override
    public void publishVenueSynced(VenueSyncedEvent event) {
        eventSender.sendAfterCommit(RabbitConfig.RK_INFRA_VENUE_SYNCED, event);
    }

    @Override
    public void publishHallSynced(HallSyncedEvent event) {
        eventSender.sendAfterCommit(RabbitConfig.RK_INFRA_HALL_SYNCED, event);
    }

    @Override
    public void publishEntityDeleted(InfrastructureEntityDeletedEvent event) {
        eventSender.sendAfterCommit(RabbitConfig.RK_INFRA_DELETED, event);
    }

    @Override
    public void publishEntityRestored(InfrastructureEntityRestoredEvent event) {
        eventSender.sendAfterCommit(RabbitConfig.RK_INFRA_RESTORED, event);
    }
}
