package dev.kostya.ticketplatform.waitingroom.services;

import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.waitingroom.integration.WaitingRoomSessionProvider;
import dev.kostya.ticketplatform.waitingroom.integration.dto.WaitingRoomSessionInfo;
import dev.kostya.ticketplatform.waitingroom.repositories.WaitingRoomSessionCache;
import dev.kostya.ticketplatform.waitingroom.repositories.WaitingRoomSessionCache.CacheLookupResult;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WaitingRoomSessionMetadataServiceImplTest {

    @Mock
    private WaitingRoomSessionCache sessionCache;
    @Mock
    private WaitingRoomSessionProvider sessionProvider;

    private WaitingRoomSessionMetadataServiceImpl service;

    private final WaitingRoomSessionInfo sampleInfo = new WaitingRoomSessionInfo(
            10L, 1L, 2L, true,
            Instant.parse("2026-05-01T10:00:00Z"),
            Instant.parse("2026-06-01T18:00:00Z"),
            Instant.parse("2026-05-01T10:00:00Z")
    );

    @BeforeEach
    void setUp() {
        service = new WaitingRoomSessionMetadataServiceImpl(
                sessionCache,
                sessionProvider,
                new SimpleMeterRegistry()
        );
    }

    @Test
    void resolve_cacheHit_returnsCachedSessionWithoutCallingProvider() {
        when(sessionCache.findBySessionId(10L)).thenReturn(new CacheLookupResult.Found(sampleInfo));

        Optional<WaitingRoomSessionInfo> result = service.resolve(10L);

        assertEquals(Optional.of(sampleInfo), result);
        verifyNoInteractions(sessionProvider);
    }

    @Test
    void resolve_negativeCacheHit_returnsEmptyWithoutCallingProvider() {
        when(sessionCache.findBySessionId(10L)).thenReturn(new CacheLookupResult.NotFound());

        assertTrue(service.resolve(10L).isEmpty());
        verifyNoInteractions(sessionProvider);
    }

    @Test
    void resolve_cacheMissAndFoundInProvider_savesFoundAndReturns() {
        when(sessionCache.findBySessionId(10L)).thenReturn(new CacheLookupResult.Miss());
        when(sessionProvider.findSession(10L)).thenReturn(Optional.of(sampleInfo));

        Optional<WaitingRoomSessionInfo> result = service.resolve(10L);

        assertEquals(Optional.of(sampleInfo), result);
        verify(sessionCache).saveFound(sampleInfo);
        verify(sessionCache, never()).saveNotFound(anyLong());
    }

    @Test
    void resolve_cacheMissAndAbsentInProvider_savesNotFoundAndThrowsOnGetRequired() {
        when(sessionCache.findBySessionId(10L)).thenReturn(new CacheLookupResult.Miss());
        when(sessionProvider.findSession(10L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> service.getRequiredSession(10L));
        verify(sessionCache).saveNotFound(10L);
        verify(sessionCache, never()).saveFound(any());
    }

    @Test
    void applySessionUpdate_cacheThrows_fallsBackToTrue() {
        when(sessionCache.updateIfPresent(sampleInfo)).thenThrow(new RuntimeException("Redis unavailable"));

        assertTrue(service.applySessionUpdate(sampleInfo));
    }
}
