package dev.kostya.ticketplatform.order.dto.response;

import java.util.List;

public record SessionSeatMapResponse(
        Long sessionId,
        List<SeatMapItemResponse> seats,
        long myHoldRemainingTtlSeconds
) {
}
