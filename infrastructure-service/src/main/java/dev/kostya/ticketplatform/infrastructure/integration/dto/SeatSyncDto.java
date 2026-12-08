package dev.kostya.ticketplatform.infrastructure.integration.dto;

import dev.kostya.ticketplatform.infrastructure.enums.SeatType;

public record SeatSyncDto(
        Long id,
        Integer rowNumber,
        Integer seatNumber,
        SeatType seatType
) {
}
