package dev.kostya.ticketplatform.order.repositories;

import java.util.List;

public record HoldOperationResult(
        Status status,
        long remainingTtlSeconds,
        List<Long> heldTicketIds,
        Long conflictTicketId,
        Integer maxSeats
) {
    public enum Status {
        OK,
        CONFLICT,
        LIMIT_EXCEEDED
    }

    public static HoldOperationResult ok(long remainingTtlSeconds, List<Long> heldTicketIds) {
        return new HoldOperationResult(
                Status.OK,
                remainingTtlSeconds,
                heldTicketIds,
                null,
                null
        );
    }

    public static HoldOperationResult conflict(Long conflictTicketId) {
        return new HoldOperationResult(
                Status.CONFLICT,
                0,
                List.of(),
                conflictTicketId,
                null
        );
    }

    public static HoldOperationResult limitExceeded(int maxSeats) {
        return new HoldOperationResult(
                Status.LIMIT_EXCEEDED,
                0,
                List.of(),
                null,
                maxSeats
        );
    }
}
