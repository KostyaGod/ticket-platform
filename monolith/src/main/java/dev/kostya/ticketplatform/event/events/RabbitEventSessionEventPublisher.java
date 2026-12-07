package dev.kostya.ticketplatform.event.events;

import dev.kostya.ticketplatform.common.config.RabbitConfig;
import dev.kostya.ticketplatform.common.events.session.EventSessionUpdatedEvent;
import dev.kostya.ticketplatform.common.messaging.RabbitEventSender;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.messaging.transport", havingValue = "rabbit")
public class RabbitEventSessionEventPublisher implements EventSessionEventPublisher {

    private final RabbitEventSender eventSender;

    @Override
    public void publishSessionUpdated(EventSessionUpdatedEvent event) {
        eventSender.sendAfterCommit(RabbitConfig.RK_SESSION_UPDATED, event);
    }
}