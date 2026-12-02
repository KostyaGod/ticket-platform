package dev.kostya.ticketplatform.common.events.infrastructure;

import dev.kostya.ticketplatform.common.events.DomainEvent;

import java.time.Instant;
import java.util.UUID;

public record VenueSyncedEvent(
        UUID eventId,
        Long venueId,
        Long cityId,
        Long organizationId,
        String name,
        Instant occurredAt
) implements DomainEvent {

    public static VenueSyncedEvent of(
            Long venueId,
            Long cityId,
            Long organizationId,
            String name
    ) {
        return new VenueSyncedEvent(
                UUID.randomUUID(),
                venueId,
                cityId,
                organizationId,
                name,
                Instant.now()
        );
    }
}

