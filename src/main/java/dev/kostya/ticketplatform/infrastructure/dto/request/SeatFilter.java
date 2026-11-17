package dev.kostya.ticketplatform.infrastructure.dto.request;

import dev.kostya.ticketplatform.common.dto.base.EntityMetadataFilter;
import dev.kostya.ticketplatform.infrastructure.enums.SeatType;

public record SeatFilter(
        Long hallId,
        Integer rowNumber,
        Integer seatNumber,
        SeatType seatType,
        EntityMetadataFilter metadataFilter
) {
}
