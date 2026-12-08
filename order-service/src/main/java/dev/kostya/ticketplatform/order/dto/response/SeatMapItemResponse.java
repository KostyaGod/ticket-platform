package dev.kostya.ticketplatform.order.dto.response;

import dev.kostya.ticketplatform.order.enums.SeatMapItemStatus;

import java.math.BigDecimal;

public record SeatMapItemResponse(
        Long ticketId,
        Long seatId,
        Integer rowNumber,
        Integer seatNumber,
        String seatType,
        BigDecimal price,
        SeatMapItemStatus status
) {
}
