package dev.kostya.ticketplatform.infrastructure.dto.request;

import dev.kostya.ticketplatform.common.enums.EntityStatus;
import dev.kostya.ticketplatform.infrastructure.dto.base.SeatKey;
import dev.kostya.ticketplatform.infrastructure.enums.SeatType;
import jakarta.validation.constraints.Positive;

import java.util.Map;

public record HallUpdateRequest(
        String name,
        Long venueId,
        EntityStatus status,
        Map<SeatKey, SeatType> rowTypes
) {
    public HallUpdateRequest {
        name = (name == null) ? null : name.trim();
    }
}
