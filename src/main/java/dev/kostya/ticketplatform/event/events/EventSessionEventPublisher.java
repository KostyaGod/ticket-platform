package dev.kostya.ticketplatform.event.events;

import dev.kostya.ticketplatform.common.events.session.EventSessionUpdatedEvent;

public interface EventSessionEventPublisher {

    void publishSessionUpdated(EventSessionUpdatedEvent event);
}
