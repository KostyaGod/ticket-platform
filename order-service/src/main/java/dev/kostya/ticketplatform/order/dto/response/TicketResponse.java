package dev.kostya.ticketplatform.order.dto.response;

import dev.kostya.ticketplatform.order.enums.OrderItemStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TicketResponse(
        Long id,
        UUID ticketCode,
        OrderItemStatus itemStatus,
        BigDecimal price,
        Long eventSessionId,
        String eventName,
        String venueName,
        String hallName,
        Instant sessionStartAt,
        int rowNumber,
        int seatNumber,
        String seatType
) {
}
