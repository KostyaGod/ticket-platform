package dev.kostya.ticketplatform.waitingroom.events;

import dev.kostya.ticketplatform.common.events.session.EventSessionUpdatedEvent;

public interface WaitingRoomSessionEventListener {
    void onSessionUpdated(EventSessionUpdatedEvent event);
}
