package dev.kostya.ticketplatform.order.repositories;

import java.util.List;

public record UserHoldState(
        List<Long> heldTicketIds,
        long remainingTtlSeconds
) {
    public static UserHoldState empty() {
        return new UserHoldState( List.of(), 0 );
    }
}
