package dev.kostya.ticketplatform.event.events;

import dev.kostya.ticketplatform.common.config.RabbitConfig;
import dev.kostya.ticketplatform.common.events.infrastructure.*;
import dev.kostya.ticketplatform.event.services.InfrastructureSnapshotService;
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
@RabbitListener(queues = RabbitConfig.EVENT_INFRA_QUEUE)
public class RabbitInfrastructureEventListener {
    private final InfrastructureSnapshotService snapshotService;

    @RabbitHandler
    public void onCitySynced(CitySyncedEvent event) {
        snapshotService.upsertCitySnapshot(event);
    }

    @RabbitHandler
    public void onVenueSynced(VenueSyncedEvent event) {
        snapshotService.upsertVenueSnapshot(event);
    }

    @RabbitHandler
    public void onHallSynced(HallSyncedEvent event) {
        snapshotService.upsertHallSnapshot(event);
    }

    @RabbitHandler
    public void onEntityDeleted(InfrastructureEntityDeletedEvent event) {
        snapshotService.handleEntityDeleted(event);
    }

    @RabbitHandler
    public void onEntityRestored(InfrastructureEntityRestoredEvent event) {
        snapshotService.handleEntityRestored(event);
    }
}
