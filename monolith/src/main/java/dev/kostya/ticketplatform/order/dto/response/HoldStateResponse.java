package dev.kostya.ticketplatform.order.dto.response;

import dev.kostya.ticketplatform.order.repositories.UserHoldState;

import java.util.List;

public record HoldStateResponse(
        Long sessionId,
        List<Long> heldTicketIds,
        long remainingTtlSeconds
) {
    public static HoldStateResponse from(Long sessionId, UserHoldState state) {
        return new HoldStateResponse(
                sessionId,
                state.heldTicketIds(),
                state.remainingTtlSeconds()
        );
    }
}
