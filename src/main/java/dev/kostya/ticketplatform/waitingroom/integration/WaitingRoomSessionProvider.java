package dev.kostya.ticketplatform.waitingroom.integration;

import dev.kostya.ticketplatform.waitingroom.integration.dto.WaitingRoomSessionInfo;

import java.util.Optional;

public interface WaitingRoomSessionProvider {
    Optional<WaitingRoomSessionInfo> findSession(Long sessionId);
}
