package dev.kostya.ticketplatform.waitingroom.dto.response;

import dev.kostya.ticketplatform.waitingroom.enums.WaitingRoomStatus;

import java.time.Instant;

public record WaitingRoomStatusResponse(
        WaitingRoomStatus status,
        Long position,
        Long queueSize,
        Long estimatedWaitSeconds,
        Instant admittedUntil,
        String queueToken
) {
    public static WaitingRoomStatusResponse admitted(Instant admittedUntil, String queueToken) {
        return new WaitingRoomStatusResponse(
                WaitingRoomStatus.ADMITTED,
                null,
                null,
                0L,
                admittedUntil,
                queueToken
        );
    }

    public static WaitingRoomStatusResponse queued(long position, long queueSize, long estimatedWaitSeconds) {
        return new WaitingRoomStatusResponse(
                WaitingRoomStatus.QUEUED,
                position,
                queueSize,
                estimatedWaitSeconds,
                null,
                null
        );
    }

    public static WaitingRoomStatusResponse notInRoom() {
        return new WaitingRoomStatusResponse(
                WaitingRoomStatus.NOT_IN_ROOM,
                null,
                null,
                null,
                null,
                null
        );
    }

    public static WaitingRoomStatusResponse salesClosed() {
        return new WaitingRoomStatusResponse(
                WaitingRoomStatus.SALES_CLOSED,
                null,
                null,
                null,
                null,
                null
        );
    }

}
