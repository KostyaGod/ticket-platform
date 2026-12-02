package dev.kostya.ticketplatform.common.events.infrastructure;

import dev.kostya.ticketplatform.common.events.DomainEvent;

import java.time.Instant;
import java.util.UUID;

public record HallSyncedEvent(
        UUID eventId,
        Long hallId,
        Long venueId,
        String name,
        Instant occurredAt
) implements DomainEvent {

    public static HallSyncedEvent of(Long hallId, Long venueId, String name) {
        return new HallSyncedEvent(
                UUID.randomUUID(),
                hallId,
                venueId,
                name,
                Instant.now()
        );
    }
}
