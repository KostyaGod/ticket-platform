package dev.kostya.ticketplatform.order.websocket.dto;

import dev.kostya.ticketplatform.order.enums.SeatMapItemStatus;

import java.time.Instant;
import java.util.List;

public record SeatMapUpdateMessage(
        Long sessionId,
        List<SeatStatusChange> changes,
        Instant occurredAt
) {
    public record SeatStatusChange(
            Long ticketId,
            SeatMapItemStatus status,
            Long holdOwnerId
    ) {}

    public static SeatMapUpdateMessage of(Long sessionId, List<SeatStatusChange> changes) {
        return new SeatMapUpdateMessage(
                sessionId,
                List.copyOf(changes),
                Instant.now()
        );
    }
}
