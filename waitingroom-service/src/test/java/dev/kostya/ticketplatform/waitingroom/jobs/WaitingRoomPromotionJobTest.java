package dev.kostya.ticketplatform.waitingroom.jobs;

import dev.kostya.ticketplatform.waitingroom.config.WaitingRoomProperties;
import dev.kostya.ticketplatform.waitingroom.integration.dto.WaitingRoomSessionInfo;
import dev.kostya.ticketplatform.waitingroom.repositories.WaitingRoomRepository;
import dev.kostya.ticketplatform.waitingroom.services.WaitingRoomSessionMetadataService;
import io.micrometer.core.instrument.Counter;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WaitingRoomPromotionJobTest {

    @Spy
    private WaitingRoomProperties properties = new WaitingRoomProperties();
    @Mock
    private WaitingRoomRepository waitingRoomRepository;
    @Mock
    private WaitingRoomSessionMetadataService sessionMetadataService;
    @Spy
    private MeterRegistry meterRegistry = new SimpleMeterRegistry();

    @InjectMocks
    private WaitingRoomPromotionJob job;

    @BeforeEach
    void setUp() {
        properties.setEnabled(true);
        properties.setMaxActivePerSession(200);
        properties.setAdmissionTtlSeconds(600);
        properties.setCashierQuotaPercent(50);
    }

    @Test
    void promoteActiveSessions_whenDisabled_doesNothing() {
        properties.setEnabled(false);

        job.promoteActiveSessions();

        verifyNoInteractions(waitingRoomRepository, sessionMetadataService);
    }

    @Test
    void promoteActiveSessions_noActiveSessions_doesNotQueryMetadataOrPromote() {
        when(waitingRoomRepository.getActiveSessionIds()).thenReturn(Set.of());

        job.promoteActiveSessions();

        verifyNoInteractions(sessionMetadataService);
        verify(waitingRoomRepository, never()).promoteBatch(anyLong(), anyInt(), anyInt(), anyLong(), anyLong());
        verify(waitingRoomRepository, never()).closeSession(anyLong());
    }

    @Test
    void promoteActiveSessions_openSession_promotesBatchWithConfiguredParams() {
        Instant now = Instant.now();
        WaitingRoomSessionInfo open = new WaitingRoomSessionInfo(
                10L, 1L, 2L, true,
                now.minus(1, ChronoUnit.HOURS),
                now.plus(1, ChronoUnit.HOURS),
                now
        );
        when(waitingRoomRepository.getActiveSessionIds()).thenReturn(Set.of(10L));
        when(sessionMetadataService.resolve(10L)).thenReturn(Optional.of(open));
        when(waitingRoomRepository.promoteBatch(eq(10L), eq(200), eq(50), eq(600_000L), anyLong()))
                .thenReturn(5);

        job.promoteActiveSessions();

        verify(waitingRoomRepository).promoteBatch(eq(10L), eq(200), eq(50), eq(600_000L), anyLong());
        verify(waitingRoomRepository, never()).closeSession(anyLong());
    }

    @Test
    void promoteActiveSessions_closedAndMissingSessions_closesRoomsWithoutPromoting() {
        Instant now = Instant.now();
        WaitingRoomSessionInfo closed = new WaitingRoomSessionInfo(
                10L, 1L, 2L, true,
                now.minus(2, ChronoUnit.HOURS),
                now.minus(1, ChronoUnit.MINUTES),
                now
        );
        when(waitingRoomRepository.getActiveSessionIds())
                .thenReturn(new LinkedHashSet<>(List.of(10L, 20L)));
        when(sessionMetadataService.resolve(10L)).thenReturn(Optional.of(closed));
        when(sessionMetadataService.resolve(20L)).thenReturn(Optional.empty());

        job.promoteActiveSessions();

        verify(waitingRoomRepository).closeSession(10L);
        verify(waitingRoomRepository).closeSession(20L);
        verify(waitingRoomRepository, never()).promoteBatch(anyLong(), anyInt(), anyInt(), anyLong(), anyLong());
    }

    @Test
    void promoteActiveSessions_errorOnOneSession_continuesProcessingRemaining() {
        Instant now = Instant.now();
        WaitingRoomSessionInfo open = new WaitingRoomSessionInfo(
                20L, 1L, 2L, true,
                now.minus(1, ChronoUnit.HOURS),
                now.plus(1, ChronoUnit.HOURS),
                now
        );
        when(waitingRoomRepository.getActiveSessionIds())
                .thenReturn(new LinkedHashSet<>(List.of(10L, 20L)));
        when(sessionMetadataService.resolve(10L)).thenThrow(new RuntimeException("Redis timeout"));
        when(sessionMetadataService.resolve(20L)).thenReturn(Optional.of(open));

        assertDoesNotThrow(() -> job.promoteActiveSessions());

        verify(waitingRoomRepository).promoteBatch(eq(20L), eq(200), eq(50), eq(600_000L), anyLong());
    }
}