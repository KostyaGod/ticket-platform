package dev.kostya.ticketplatform.waitingroom.repositories;

import dev.kostya.ticketplatform.waitingroom.enums.QueueType;
import dev.kostya.ticketplatform.waitingroom.enums.WaitingRoomStatus;

import java.util.Set;

public interface WaitingRoomRepository {

    JoinResult joinOrAdmit(
            Long sessionId,
            Long userId,
            QueueType queueType,
            WaitingRoomStatus waitingRoomStatus
    );

    int promoteBatch(
            Long sessionId,
            int maxActive,
            int cashierQuotaPercent,
            long admissionTtlMs,
            long nowMs
    );

    UserRoomState getStatus(
            Long sessionId,
            Long userId,
            QueueType queueType,
            long nowMs
    );

    boolean hasActiveAccess(Long sessionId, Long userId, long nowMs);

    void leave(Long sessionId, Long userId);

    void releaseActiveSlot(Long sessionId, Long userId);

    Set<Long> getActiveSessionIds();

    record JoinResult(
            boolean admitted,
            long expiresAtMs,
            long position,
            long queueSize
    ) {}
    record UserRoomState(
            WaitingRoomStatus status,
            Long position,
            Long queueSize,
            Long expiresAtMs
    ) {}
}
