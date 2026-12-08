package dev.kostya.ticketplatform.waitingroom.services;

import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.waitingroom.integration.WaitingRoomSessionProvider;
import dev.kostya.ticketplatform.waitingroom.integration.dto.WaitingRoomSessionInfo;
import dev.kostya.ticketplatform.waitingroom.repositories.RedisWaitingRoomSessionCache;
import dev.kostya.ticketplatform.waitingroom.repositories.WaitingRoomSessionCache;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.*;

import static dev.kostya.ticketplatform.waitingroom.repositories.WaitingRoomSessionCache.CacheLookupResult;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;


@ExtendWith(MockitoExtension.class)
class WaitingRoomSessionMetadataServiceTest {

    @Mock
    private WaitingRoomSessionCache sessionCache;
    @Mock
    private WaitingRoomSessionProvider sessionProvider;
    @Spy
    private MeterRegistry meterRegistry = new SimpleMeterRegistry();

    @InjectMocks
    private WaitingRoomSessionMetadataServiceImpl service;

    private WaitingRoomSessionInfo sessionInfo;

    @BeforeEach
    void setUp() {
        Instant now = Instant.now();
        sessionInfo = new WaitingRoomSessionInfo(
                10L, 100L, 200L, true,
                now.minus(1, ChronoUnit.HOURS),
                now.plus(1, ChronoUnit.HOURS),
                now
        );
    }

    @Test
    void resolve_cacheHit_returnsCachedWithoutCallingProvider() {
        when(sessionCache.findBySessionId(10L))
                .thenReturn(new CacheLookupResult.Found(sessionInfo));

        Optional<WaitingRoomSessionInfo> result = service.resolve(10L);

        assertEquals(Optional.of(sessionInfo), result);
        verifyNoInteractions(sessionProvider);
    }

    @Test
    void resolve_cachedNotFound_returnsEmptyWithoutCallingProvider() {
        when(sessionCache.findBySessionId(10L))
                .thenReturn(new RedisWaitingRoomSessionCache.CacheLookupResult.NotFound());

        assertTrue(service.resolve(10L).isEmpty());
        verifyNoInteractions(sessionProvider);
    }

    @Test
    void getRequiredSession_cacheMissNotFound_savesNegativeCacheAndThrows404() {
        when(sessionCache.findBySessionId(10L))
                .thenReturn(new RedisWaitingRoomSessionCache.CacheLookupResult.Miss());
        when(sessionProvider.findSession(10L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> service.getRequiredSession(10L));
        verify(sessionCache).saveNotFound(10L);
    }

    @Test
    void resolve_concurrentCacheMisses_callsProviderOnlyOnce() throws Exception {
        int threads = 10;
        CountDownLatch allReady = new CountDownLatch(threads);
        CountDownLatch providerEntered = new CountDownLatch(1);
        CountDownLatch releaseProvider = new CountDownLatch(1);

        when(sessionCache.findBySessionId(10L))
                .thenReturn(new RedisWaitingRoomSessionCache.CacheLookupResult.Miss());
        when(sessionProvider.findSession(10L)).thenAnswer(inv -> {
            providerEntered.countDown();
            assertTrue(releaseProvider.await(5, TimeUnit.SECONDS));
            return Optional.of(sessionInfo);
        });

        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Future<Optional<WaitingRoomSessionInfo>>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    allReady.countDown();
                    assertTrue(allReady.await(5, TimeUnit.SECONDS));
                    return service.resolve(10L);
                }));
            }

            assertTrue(providerEntered.await(5, TimeUnit.SECONDS));
            // Даём остальным потокам дойти до putIfAbsent и встать на ожидание общего future
            Thread.sleep(50);
            releaseProvider.countDown();

            for (Future<Optional<WaitingRoomSessionInfo>> f : futures) {
                assertEquals(Optional.of(sessionInfo), f.get(5, TimeUnit.SECONDS));
            }
        }

        verify(sessionProvider, times(1)).findSession(10L);
        verify(sessionCache, times(1)).saveFound(sessionInfo);
    }

    @Test
    void resolve_providerThrows_propagatesErrorAndCleansUpInFlight() {
        when(sessionCache.findBySessionId(10L))
                .thenReturn(new RedisWaitingRoomSessionCache.CacheLookupResult.Miss());
        when(sessionProvider.findSession(10L))
                .thenThrow(new IllegalStateException("Order service timeout"))
                .thenReturn(Optional.of(sessionInfo));

        assertThrows(IllegalStateException.class, () -> service.resolve(10L));

        // После сбоя запись должна быть удалена из inFlightLoads, и повторный вызов проходит успешно
        assertEquals(Optional.of(sessionInfo), service.resolve(10L));
        verify(sessionProvider, times(2)).findSession(10L);
    }

    @Test
    void applySessionUpdate_redisThrows_swallowsExceptionAndReturnsTrue() {
        when(sessionCache.updateIfPresent(sessionInfo)).thenThrow(new RuntimeException("Redis down"));

        assertTrue(service.applySessionUpdate(sessionInfo));
    }
}
