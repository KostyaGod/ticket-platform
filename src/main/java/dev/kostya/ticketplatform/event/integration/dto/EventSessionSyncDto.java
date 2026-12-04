package dev.kostya.ticketplatform.event.integration.dto;

import dev.kostya.ticketplatform.common.enums.EventSessionStatus;

import java.time.Instant;

public record EventSessionSyncDto(
        Long sessionId,
        Long organizationId,
        Long venueId,
        Long hallId,
        String eventName,
        String venueName,
        String hallName,
        boolean scheduled,
        Instant salesStartAt,
        Instant salesEndAt,
        Instant startAt
) {
    public EventSessionSyncDto(
            Long sessionId,
            Long organizationId,
            Long venueId,
            Long hallId,
            String eventName,
            String venueName,
            String hallName,
            EventSessionStatus status,
            Instant salesStartAt,
            Instant salesEndAt,
            Instant startAt
    ) {
        this(
                sessionId,
                organizationId,
                venueId,
                hallId,
                eventName,
                venueName,
                hallName,
                EventSessionStatus.SCHEDULED.equals(status),
                salesStartAt,
                salesEndAt,
                startAt
        );
    }
}
