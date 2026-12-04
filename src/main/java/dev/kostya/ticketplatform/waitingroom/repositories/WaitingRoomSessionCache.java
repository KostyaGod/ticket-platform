package dev.kostya.ticketplatform.waitingroom.repositories;

import dev.kostya.ticketplatform.waitingroom.integration.dto.WaitingRoomSessionInfo;

public interface WaitingRoomSessionCache {
    sealed interface CacheLookupResult {
        record Miss() implements CacheLookupResult {}
        record NotFound() implements CacheLookupResult {}
        record Found(WaitingRoomSessionInfo sessionInfo) implements CacheLookupResult {}
    }

    CacheLookupResult findBySessionId(Long sessionId);
    void saveFound(WaitingRoomSessionInfo info);
    void saveNotFound(Long sessionId);
    boolean updateIfPresent(WaitingRoomSessionInfo info);
}
