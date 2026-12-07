package dev.kostya.ticketplatform.infrastructure.dto.request;

import dev.kostya.ticketplatform.common.enums.EntityStatus;
import dev.kostya.ticketplatform.infrastructure.enums.SeatType;

public record SeatUpdateRequest(
        Long hallId,
        Integer rowNumber,
        Integer seatNumber,
        SeatType seatType,
        EntityStatus status
) {
}
