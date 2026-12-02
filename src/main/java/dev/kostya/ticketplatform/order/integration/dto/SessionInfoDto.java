package dev.kostya.ticketplatform.order.integration.dto;

import java.time.Instant;

public record SessionInfoDto(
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
    public boolean isSalesOpen(Instant now) {
        return scheduled
                && !now.isBefore(salesStartAt)
                && !now.isAfter(salesEndAt);
    }
}
