package dev.kostya.ticketplatform.waitingroom.services;

import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.waitingroom.integration.WaitingRoomSessionProvider;
import dev.kostya.ticketplatform.waitingroom.integration.dto.WaitingRoomSessionInfo;
import dev.kostya.ticketplatform.waitingroom.repositories.WaitingRoomSessionCache;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;

import static dev.kostya.ticketplatform.waitingroom.repositories.WaitingRoomSessionCache.CacheLookupResult;

@Slf4j
@Service
@RequiredArgsConstructor
public class WaitingRoomSessionMetadataServiceImpl implements WaitingRoomSessionMetadataService {
    private final WaitingRoomSessionCache sessionCache;
    private final WaitingRoomSessionProvider sessionProvider;
    private final ConcurrentHashMap<Long, CompletableFuture<Optional<WaitingRoomSessionInfo>>> inFlightLoads = new ConcurrentHashMap<>();
    private final MeterRegistry meterRegistry;

    @Override
    public Optional<WaitingRoomSessionInfo> resolve(Long sessionId) {
        return switch (sessionCache.findBySessionId( sessionId )) {
            case CacheLookupResult.Found(var info) -> {
                recordCacheMetric("hit");
                yield Optional.of(info);
            }
            case CacheLookupResult.NotFound() -> {
                recordCacheMetric("negative_hit");
                yield Optional.empty();
            }
            case CacheLookupResult.Miss() -> {
                recordCacheMetric("miss");
                yield loadAndCacheSingleflight(sessionId);
            }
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
            return true;
        }
    }

    private Optional<WaitingRoomSessionInfo> loadAndCacheSingleflight(Long sessionId) {
        CompletableFuture<Optional<WaitingRoomSessionInfo>> ownFuture = new CompletableFuture<>();
        CompletableFuture<Optional<WaitingRoomSessionInfo>> existing
                = inFlightLoads.putIfAbsent( sessionId, ownFuture  );
        if  (existing != null) {
            return awaitResult( existing );
        }

        try {
            Optional<WaitingRoomSessionInfo> loaded = loadAndCache( sessionId );
            ownFuture.complete(loaded);
            return loaded;
        } catch (Throwable ex) {
            ownFuture.completeExceptionally( ex );
            throw ex;
        } finally {
            inFlightLoads.remove( sessionId, ownFuture );
        }
    }

    private Optional<WaitingRoomSessionInfo> awaitResult(
            CompletableFuture<Optional<WaitingRoomSessionInfo>> future
    ) {
        try {
            return future.join();
        } catch (CompletionException ex) {
            if (ex.getCause() instanceof RuntimeException runtimeEx) {
                throw runtimeEx;
            }
            throw ex;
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

    private void recordCacheMetric(String result) {
        meterRegistry.counter("ticketplatform.waitingroom.cache.requests", "result", result).increment();
    }
}
