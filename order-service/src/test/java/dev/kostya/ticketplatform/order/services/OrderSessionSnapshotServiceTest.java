package dev.kostya.ticketplatform.order.services;

import dev.kostya.ticketplatform.common.enums.EventSessionStatus;
import dev.kostya.ticketplatform.common.events.session.EventSessionUpdatedEvent;
import dev.kostya.ticketplatform.order.entity.OrderSessionSnapshot;
import dev.kostya.ticketplatform.order.repositories.SessionSnapshotRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderSessionSnapshotServiceTest {

    @Mock
    private SessionSnapshotRepository snapshotRepository;

    @InjectMocks
    private OrderSessionSnapshotService service;

    @Test
    void handleSessionUpdated_freshEvent_updatesAndSavesSnapshot() {
        Instant older = Instant.parse("2026-06-01T10:00:00Z");
        Instant newer = Instant.parse("2026-06-01T11:00:00Z");

        OrderSessionSnapshot snapshot = new OrderSessionSnapshot();
        snapshot.setId(10L);
        snapshot.setEventName("Old Show");
        snapshot.setScheduled(true);
        snapshot.setSyncedAt(older);

        EventSessionUpdatedEvent event = new EventSessionUpdatedEvent(
                UUID.randomUUID(), 10L, 1L, 2L,
                "New Show", "Arena", "Main Hall",
                EventSessionStatus.CANCELLED, false,
                Instant.parse("2026-05-01T10:00:00Z"),
                Instant.parse("2026-06-01T18:00:00Z"),
                Instant.parse("2026-06-01T19:00:00Z"),
                newer
        );

        when(snapshotRepository.findById(10L)).thenReturn(Optional.of(snapshot));

        service.handleSessionUpdated(event);

        assertEquals("New Show", snapshot.getEventName());
        assertFalse(snapshot.isScheduled());
        assertEquals(newer, snapshot.getSyncedAt());
        verify(snapshotRepository).save(snapshot);
    }

    @Test
    void handleSessionUpdated_staleEvent_isIgnored() {
        Instant newer = Instant.parse("2026-06-01T12:00:00Z");
        Instant older = Instant.parse("2026-06-01T11:00:00Z");

        OrderSessionSnapshot snapshot = new OrderSessionSnapshot();
        snapshot.setId(10L);
        snapshot.setEventName("Current Show");
        snapshot.setScheduled(true);
        snapshot.setSyncedAt(newer);

        EventSessionUpdatedEvent stale = new EventSessionUpdatedEvent(
                UUID.randomUUID(), 10L, 1L, 2L,
                "Old Show", "Arena", "Main Hall",
                EventSessionStatus.CANCELLED, false,
                Instant.parse("2026-05-01T10:00:00Z"),
                Instant.parse("2026-06-01T18:00:00Z"),
                Instant.parse("2026-06-01T19:00:00Z"),
                older
        );

        when(snapshotRepository.findById(10L)).thenReturn(Optional.of(snapshot));

        service.handleSessionUpdated(stale);

        assertEquals("Current Show", snapshot.getEventName());
        assertTrue(snapshot.isScheduled());
        verify(snapshotRepository, never()).save(any());
    }

    @Test
    void handleSessionUpdated_unknownSession_doesNotSave() {
        EventSessionUpdatedEvent event = EventSessionUpdatedEvent.of(
                99L, 1L, 2L, "Show", "Arena", "Hall",
                EventSessionStatus.SCHEDULED, false,
                Instant.now(), Instant.now().plusSeconds(3600), Instant.now().plusSeconds(7200)
        );

        when(snapshotRepository.findById(99L)).thenReturn(Optional.empty());

        service.handleSessionUpdated(event);

        verify(snapshotRepository, never()).save(any());
    }
}
