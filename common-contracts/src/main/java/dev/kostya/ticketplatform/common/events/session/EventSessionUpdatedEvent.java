package dev.kostya.ticketplatform.common.events.session;

import com.fasterxml.jackson.annotation.JsonIgnore;
import dev.kostya.ticketplatform.common.enums.EventSessionStatus;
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
        EventSessionStatus sessionStatus,
        boolean deleted,
        Instant salesStartAt,
        Instant salesEndAt,
        Instant startAt,
        Instant occurredAt
) implements DomainEvent {

    @JsonIgnore
    public boolean isOpenableForSales() {
        return !deleted
                && sessionStatus == EventSessionStatus.SCHEDULED;
    }

    public static EventSessionUpdatedEvent of(
            Long eventSessionId,
            Long organizationId,
            Long venueId,
            String eventName,
            String venueName,
            String hallName,
            EventSessionStatus sessionStatus,
            boolean deleted,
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
                sessionStatus,
                deleted,
                salesStartAt,
                salesEndAt,
                startAt,
                Instant.now()
        );
    }
}
