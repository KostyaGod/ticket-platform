package dev.kostya.ticketplatform.common.events.infrastructure;

import dev.kostya.ticketplatform.common.events.DomainEvent;

import java.time.Instant;
import java.util.UUID;

public record CitySyncedEvent(
        UUID eventId,
        Long cityId,
        String name,
        Instant occurredAt
) implements DomainEvent {

    public static CitySyncedEvent of(Long cityId, String name) {
        return new CitySyncedEvent(
                UUID.randomUUID(),
                cityId,
                name,
                Instant.now()
        );
    }
}
