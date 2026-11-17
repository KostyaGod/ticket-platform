package dev.kostya.ticketplatform.infrastructure.sync.dto;

import dev.kostya.ticketplatform.infrastructure.entity.Seat;
import dev.kostya.ticketplatform.infrastructure.enums.SeatType;

public record SeatSyncDto(
        Long id,
        int rowNumber,
        int seatNumber,
        SeatType seatType,
        Long hallId
) {
    public SeatSyncDto(Seat seat) {
        this(
                seat.getId(),
                seat.getRowNumber(),
                seat.getSeatNumber(),
                seat.getSeatType(),
                seat.getHallId()
        );
    }
}
