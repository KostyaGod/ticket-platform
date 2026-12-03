package dev.kostya.ticketplatform.waitingroom.integration.dto;

import java.time.Instant;

public record WaitingRoomSessionInfo(
        Long sessionId,
        Long organizationId,
        Long venueId,
        boolean scheduled,
        Instant salesStartAt,
        Instant salesEndAt,
        Instant syncedAt
) {
    public boolean isSalesOpen(Instant now) {
        return scheduled
                && !now.isBefore(salesStartAt)
                && !now.isAfter(salesEndAt);
    }
}
