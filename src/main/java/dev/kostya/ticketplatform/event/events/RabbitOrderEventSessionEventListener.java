package dev.kostya.ticketplatform.event.events;

import dev.kostya.ticketplatform.common.config.RabbitConfig;
import dev.kostya.ticketplatform.common.events.session.EventSessionUpdatedEvent;
import dev.kostya.ticketplatform.order.services.OrderSessionSnapshotService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.messaging.transport", havingValue = "rabbit")
public class RabbitOrderEventSessionEventListener {
    private final OrderSessionSnapshotService snapshotService;

    @RabbitListener(queues = RabbitConfig.ORDER_SESSION_QUEUE)
    public void onSessionUpdated(EventSessionUpdatedEvent event) {
        log.info("Received EventSessionUpdatedEvent {} via RabbitMQ for session {}, openableForSales={}",
                event.eventId(), event.eventSessionId(), event.isOpenableForSales());
        snapshotService.handleSessionUpdated(event);
    }
}
