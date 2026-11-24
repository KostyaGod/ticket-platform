package dev.kostya.ticketplatform.infrastructure.dto.request;

import dev.kostya.ticketplatform.infrastructure.dto.base.SeatKey;
import dev.kostya.ticketplatform.infrastructure.enums.SeatType;
import jakarta.validation.constraints.Positive;

import java.util.Map;

public record SeatMapCreateRequest(
        @Positive(message = "Row count must be positive")
        Integer rowCount,

        @Positive(message = "Seat count must be positive")
        Integer seatCount,

        Map<SeatKey, SeatType> rowTypes
) {
}
