package dev.kostya.ticketplatform.common.events.session;

import dev.kostya.ticketplatform.common.events.DomainEvent;

import java.time.Instant;
import java.util.UUID;

public record EventSessionUpdatedEvent(
        UUID eventId,
        Long eventSessionId,
        Long organizationId,
        Long venueId,
        String eventName,
        String venueName,
        String hallName,
        boolean scheduled,
        Instant salesStartAt,
        Instant salesEndAt,
        Instant startAt,
        Instant occurredAt
) implements DomainEvent {
    public static EventSessionUpdatedEvent of(
            Long eventSessionId,
            Long organizationId,
            Long venueId,
            String eventName,
            String venueName,
            String hallName,
            boolean scheduled,
            Instant salesStartAt,
            Instant salesEndAt,
            Instant startAt
    ) {
        return new EventSessionUpdatedEvent(
                UUID.randomUUID(),
                eventSessionId,
                organizationId,
                venueId,
                eventName,
                venueName,
                hallName,
                scheduled,
                salesStartAt,
                salesEndAt,
                startAt,
                Instant.now()
        );
    }
}
