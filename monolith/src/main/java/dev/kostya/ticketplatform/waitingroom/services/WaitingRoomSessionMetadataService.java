package dev.kostya.ticketplatform.waitingroom.services;

import dev.kostya.ticketplatform.waitingroom.integration.dto.WaitingRoomSessionInfo;

import java.util.Optional;

public interface WaitingRoomSessionMetadataService {
    Optional<WaitingRoomSessionInfo> resolve(Long sessionId);
    WaitingRoomSessionInfo getRequiredSession(Long sessionId);
    boolean applySessionUpdate(WaitingRoomSessionInfo updatedInfo);
}
