package dev.kostya.ticketplatform.infrastructure.dto.response;

import dev.kostya.ticketplatform.common.dto.base.EntityMetadata;
import dev.kostya.ticketplatform.infrastructure.entity.Seat;
import dev.kostya.ticketplatform.infrastructure.enums.SeatType;

public record SeatDetailsResponse(
        Long id,
        Long hallId,
        Integer rowNumber,
        Integer seatNumber,
        SeatType seatType,
        EntityMetadata<Seat> metadata
) {
}
