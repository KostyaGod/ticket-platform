package dev.kostya.ticketplatform.waitingroom.events;

import dev.kostya.ticketplatform.common.config.RabbitConfig;
import dev.kostya.ticketplatform.common.events.session.EventSessionUpdatedEvent;
import dev.kostya.ticketplatform.waitingroom.integration.dto.WaitingRoomSessionInfo;
import dev.kostya.ticketplatform.waitingroom.repositories.WaitingRoomRepository;
import dev.kostya.ticketplatform.waitingroom.services.WaitingRoomSessionMetadataService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.messaging.transport", havingValue = "rabbit")
public class RabbitWaitingRoomSessionEventListener implements WaitingRoomSessionEventListener {

    private final WaitingRoomSessionMetadataService sessionMetadataService;
    private final WaitingRoomRepository waitingRoomRepository;

    @Override
    @RabbitListener(queues = RabbitConfig.WAITINGROOM_SESSION_QUEUE)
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
            log.debug("Ignoring stale EventSessionUpdatedEvent {} via RabbitMQ for session {}",
                    event.eventId(), event.eventSessionId());
            return;
        }
        if (!updatedInfo.isSalesOpen(Instant.now())) {
            waitingRoomRepository.closeSession(event.eventSessionId());
            log.info("Closed waiting room for session {} via RabbitMQ after EventSessionUpdatedEvent {} (deleted={})",
                    event.eventSessionId(), event.eventId(), event.deleted());
        }
    }
}