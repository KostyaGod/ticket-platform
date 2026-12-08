package dev.kostya.ticketplatform.event.events;

import dev.kostya.ticketplatform.common.events.session.EventSessionUpdatedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.messaging.transport", havingValue = "spring", matchIfMissing = true)
public class SpringEventSessionEventPublisher implements EventSessionEventPublisher {
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public void publishSessionUpdated(EventSessionUpdatedEvent event) {
        eventPublisher.publishEvent( event );
    }
}
