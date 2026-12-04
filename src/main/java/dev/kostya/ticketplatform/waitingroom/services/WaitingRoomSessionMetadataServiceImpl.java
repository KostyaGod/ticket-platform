package dev.kostya.ticketplatform.waitingroom.services;

import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.waitingroom.integration.WaitingRoomSessionProvider;
import dev.kostya.ticketplatform.waitingroom.integration.dto.WaitingRoomSessionInfo;
import dev.kostya.ticketplatform.waitingroom.repositories.WaitingRoomSessionCache;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Optional;

import static dev.kostya.ticketplatform.waitingroom.repositories.WaitingRoomSessionCache.CacheLookupResult;

@Slf4j
@Service
@RequiredArgsConstructor
public class WaitingRoomSessionMetadataServiceImpl implements WaitingRoomSessionMetadataService {
    private final WaitingRoomSessionCache sessionCache;
    private final WaitingRoomSessionProvider sessionProvider;

    @Override
    public Optional<WaitingRoomSessionInfo> resolve(Long sessionId) {
        return switch (sessionCache.findBySessionId( sessionId )) {
            case CacheLookupResult.Found(var info) ->  Optional.of( info );
            case CacheLookupResult.NotFound() -> Optional.empty();
            case CacheLookupResult.Miss() -> loadAndCache( sessionId );
        };
    }

    @Override
    public WaitingRoomSessionInfo getRequiredSession(Long sessionId) {
        return resolve( sessionId )
                .orElseThrow(() -> new EntityNotFoundException("Session", sessionId));
    }

    @Override
    public boolean applySessionUpdate(WaitingRoomSessionInfo updatedInfo) {
        try {
            return sessionCache.updateIfPresent( updatedInfo );
        } catch (Exception ex) {
            log.warn("Failed to update waiting room session cache for session {}: {}",
                    updatedInfo.sessionId(), ex.getMessage(), ex);
            return false;
        }
    }

    private Optional<WaitingRoomSessionInfo> loadAndCache(Long sessionId) {
        Optional<WaitingRoomSessionInfo> loaded = sessionProvider.findSession( sessionId );
        if (loaded.isPresent()) {
            sessionCache.saveFound( loaded.get() );
        } else {
            sessionCache.saveNotFound( sessionId );
        }
        return loaded;
    }
}
