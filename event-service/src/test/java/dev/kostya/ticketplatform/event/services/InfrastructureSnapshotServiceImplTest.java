package dev.kostya.ticketplatform.event.services;

import dev.kostya.ticketplatform.common.events.infrastructure.*;
import dev.kostya.ticketplatform.common.events.session.EventSessionUpdatedEvent;
import dev.kostya.ticketplatform.event.entity.*;
import dev.kostya.ticketplatform.common.enums.EventSessionStatus;
import dev.kostya.ticketplatform.event.events.EventSessionEventPublisher;
import dev.kostya.ticketplatform.event.mapper.SyncMapper;
import dev.kostya.ticketplatform.event.repositories.CitySnapshotRepository;
import dev.kostya.ticketplatform.event.repositories.EventSessionRepository;
import dev.kostya.ticketplatform.event.repositories.HallSnapshotRepository;
import dev.kostya.ticketplatform.event.repositories.VenueSnapshotRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InfrastructureSnapshotServiceImplTest {

    @Mock
    private CitySnapshotRepository cityRepository;
    @Mock
    private VenueSnapshotRepository venueRepository;
    @Mock
    private HallSnapshotRepository hallRepository;
    @Mock
    private EventSessionRepository eventSessionRepository;
    @Mock
    private EventSessionEventPublisher sessionEventPublisher;
    @Mock
    private SyncMapper syncMapper;
    @Mock
    private EntityManager entityManager;
    @Mock
    private JdbcTemplate jdbcTemplate;

    @InjectMocks
    private InfrastructureSnapshotServiceImpl service;

    @Test
    void upsertCitySnapshot_staleEvent_isIgnored() {
        Instant newer = Instant.parse("2026-06-01T12:00:00Z");
        Instant older = Instant.parse("2026-06-01T11:00:00Z");

        CitySnapshot existing = new CitySnapshot(1L, "Current Name");
        existing.setSyncedAt(newer);

        when(cityRepository.findById(1L)).thenReturn(Optional.of(existing));

        service.upsertCitySnapshot(new CitySyncedEvent(UUID.randomUUID(), 1L, "Old Name", older));

        assertEquals("Current Name", existing.getName());
        verify(cityRepository, never()).save(any());
    }

    @Test
    void upsertVenueSnapshot_newVenue_setsCorrectVenueIdAndOrganizationId() {
        Instant now = Instant.parse("2026-06-01T12:00:00Z");
        CitySnapshot cityRef = new CitySnapshot(10L, "Moscow");

        when(venueRepository.findById(20L)).thenReturn(Optional.empty());
        when(entityManager.getReference(CitySnapshot.class, 10L)).thenReturn(cityRef);

        service.upsertVenueSnapshot(new VenueSyncedEvent(UUID.randomUUID(), 20L, 10L, 100L, "Arena", now));

        ArgumentCaptor<VenueSnapshot> captor = ArgumentCaptor.forClass(VenueSnapshot.class);
        verify(venueRepository).save(captor.capture());
        VenueSnapshot saved = captor.getValue();
        assertEquals(20L, saved.getId());
        assertEquals(10L, saved.getCityId());
        assertEquals(100L, saved.getOrganizationId());
        assertEquals("Arena", saved.getName());
        assertEquals(now, saved.getSyncedAt());
    }

    @Test
    void upsertHallSnapshot_freshEventWithNameChange_savesAndRepublishesSessions() {
        Instant older = Instant.parse("2026-06-01T11:00:00Z");
        Instant newer = Instant.parse("2026-06-01T12:00:00Z");

        CitySnapshot city = new CitySnapshot(10L, "Moscow");
        VenueSnapshot venue = new VenueSnapshot(20L, "Arena", city, 100L);
        HallSnapshot existing = new HallSnapshot(30L, "Old Hall", venue);
        existing.setSyncedAt(older);

        Event event = new Event();
        event.setId(1L);
        event.setName("Show");
        EventSession session = buildSession(500L, event, city, venue, existing);

        when(hallRepository.findById(30L)).thenReturn(Optional.of(existing));
        when(entityManager.getReference(VenueSnapshot.class, 20L)).thenReturn(venue);
        when(eventSessionRepository.findAllActiveByHallIdWithDetails(30L)).thenReturn(List.of(session));

        service.upsertHallSnapshot(new HallSyncedEvent(UUID.randomUUID(), 30L, 20L, "New Hall", newer));

        assertEquals("New Hall", existing.getName());
        assertEquals(newer, existing.getSyncedAt());
        verify(hallRepository).save(existing);

        ArgumentCaptor<EventSessionUpdatedEvent> captor = ArgumentCaptor.forClass(EventSessionUpdatedEvent.class);
        verify(sessionEventPublisher).publishSessionUpdated(captor.capture());
        assertEquals("New Hall", captor.getValue().hallName());
        assertEquals(EventSessionStatus.SCHEDULED, captor.getValue().sessionStatus());
        assertFalse(captor.getValue().deleted());
        assertTrue(captor.getValue().isOpenableForSales());
    }

    @Test
    void upsertVenueSnapshot_cityOrOrgChanged_updatesSessionsAndRepublishes() {
        Instant older = Instant.parse("2026-06-01T11:00:00Z");
        Instant newer = Instant.parse("2026-06-01T12:00:00Z");

        CitySnapshot oldCity = new CitySnapshot(10L, "Moscow");
        CitySnapshot newCity = new CitySnapshot(11L, "Saint Petersburg");
        VenueSnapshot existing = new VenueSnapshot(20L, "Arena", oldCity, 100L);
        existing.setSyncedAt(older);

        HallSnapshot hall = new HallSnapshot(30L, "Main Hall", existing);
        Event event = new Event();
        event.setId(1L);
        event.setName("Show");
        EventSession session = buildSession(500L, event, newCity, existing, hall);
        session.setOrganizationId(200L);

        when(venueRepository.findById(20L)).thenReturn(Optional.of(existing));
        when(entityManager.getReference(CitySnapshot.class, 11L)).thenReturn(newCity);
        when(eventSessionRepository.findAllActiveByVenueIdWithDetails(20L)).thenReturn(List.of(session));

        service.upsertVenueSnapshot(new VenueSyncedEvent(UUID.randomUUID(), 20L, 11L, 200L, "Arena", newer));

        verify(venueRepository).save(existing);
        verify(eventSessionRepository).updateCityAndOrganizationByVenueId(20L, 11L, 200L);
        ArgumentCaptor<EventSessionUpdatedEvent> captor = ArgumentCaptor.forClass(EventSessionUpdatedEvent.class);
        verify(sessionEventPublisher).publishSessionUpdated(captor.capture());
        assertEquals(200L, captor.getValue().organizationId());
    }

    @Test
    void upsertHallSnapshot_venueChanged_updatesSessionLocationAndRepublishes() {
        Instant older = Instant.parse("2026-06-01T11:00:00Z");
        Instant newer = Instant.parse("2026-06-01T12:00:00Z");

        CitySnapshot oldCity = new CitySnapshot(10L, "Moscow");
        VenueSnapshot oldVenue = new VenueSnapshot(20L, "Old Arena", oldCity, 100L);
        CitySnapshot newCity = new CitySnapshot(11L, "Kazan");
        VenueSnapshot newVenue = new VenueSnapshot(21L, "New Arena", newCity, 200L);

        HallSnapshot existing = new HallSnapshot(30L, "Main Hall", oldVenue);
        existing.setSyncedAt(older);

        Event event = new Event();
        event.setId(1L);
        event.setName("Show");
        EventSession session = buildSession(500L, event, newCity, newVenue, existing);
        session.setOrganizationId(200L);

        when(hallRepository.findById(30L)).thenReturn(Optional.of(existing));
        when(entityManager.getReference(VenueSnapshot.class, 21L)).thenReturn(newVenue);
        when(venueRepository.findById(21L)).thenReturn(Optional.of(newVenue));
        when(eventSessionRepository.findAllActiveByHallIdWithDetails(30L)).thenReturn(List.of(session));

        service.upsertHallSnapshot(new HallSyncedEvent(UUID.randomUUID(), 30L, 21L, "Main Hall", newer));

        verify(hallRepository).save(existing);
        verify(eventSessionRepository).updateLocationByHallId(30L, 21L, 11L, 200L);
        ArgumentCaptor<EventSessionUpdatedEvent> captor = ArgumentCaptor.forClass(EventSessionUpdatedEvent.class);
        verify(sessionEventPublisher).publishSessionUpdated(captor.capture());
        assertEquals(21L, captor.getValue().venueId());
        assertEquals(200L, captor.getValue().organizationId());
    }

    @Test
    void upsertHallSnapshot_staleEvent_isIgnored() {
        Instant newer = Instant.parse("2026-06-01T12:00:00Z");
        Instant older = Instant.parse("2026-06-01T11:00:00Z");

        HallSnapshot existing = new HallSnapshot(30L, "Current Hall", null);
        existing.setSyncedAt(newer);

        when(hallRepository.findById(30L)).thenReturn(Optional.of(existing));

        service.upsertHallSnapshot(new HallSyncedEvent(UUID.randomUUID(), 30L, 20L, "Stale Hall", older));

        assertEquals("Current Hall", existing.getName());
        verify(hallRepository, never()).save(any());
        verifyNoInteractions(sessionEventPublisher);
    }

    @Test
    void handleEntityDeleted_hall_softDeletesActiveSessionsAndClosesSales() {
        UUID opId = UUID.randomUUID();
        Instant now = Instant.parse("2026-06-01T12:00:00Z");

        CitySnapshot city = new CitySnapshot(10L, "Moscow");
        VenueSnapshot venue = new VenueSnapshot(20L, "Arena", city, 100L);
        HallSnapshot hall = new HallSnapshot(30L, "Hall A", venue);
        Event event = new Event();
        event.setId(1L);
        event.setName("Show");
        EventSession session = buildSession(500L, event, city, venue, hall);

        when(eventSessionRepository.findAllActiveByHallIdWithDetails(30L)).thenReturn(List.of(session));

        service.handleEntityDeleted(new InfrastructureEntityDeletedEvent(
                UUID.randomUUID(), InfrastructureEntityType.HALL, 30L, opId, now
        ));

        verify(hallRepository).softDeleteById(30L, opId, now);
        assertTrue(session.isDeleted());
        assertEquals(opId, session.getDeletionOperationId());

        ArgumentCaptor<EventSessionUpdatedEvent> captor = ArgumentCaptor.forClass(EventSessionUpdatedEvent.class);
        verify(sessionEventPublisher).publishSessionUpdated(captor.capture());
        assertTrue(captor.getValue().deleted());
        assertFalse(captor.getValue().isOpenableForSales());
    }

    @Test
    void handleEntityRestored_hall_restoresOnlySessionsWhoseEventIsNotDeleted() {
        UUID opId = UUID.randomUUID();
        Instant now = Instant.parse("2026-06-01T12:00:00Z");

        CitySnapshot city = new CitySnapshot(10L, "Moscow");
        VenueSnapshot venue = new VenueSnapshot(20L, "Arena", city, 100L);
        HallSnapshot hall = new HallSnapshot(30L, "Hall A", venue);

        Event activeEvent = new Event();
        activeEvent.setId(1L);
        activeEvent.setName("Active Show");
        EventSession restorable = buildSession(500L, activeEvent, city, venue, hall);
        restorable.markDeleted(opId);

        Event deletedEvent = new Event();
        deletedEvent.setId(2L);
        deletedEvent.setName("Deleted Show");
        deletedEvent.markDeleted();
        EventSession skipped = buildSession(501L, deletedEvent, city, venue, hall);
        skipped.markDeleted(opId);

        when(eventSessionRepository.findAllByHallIdAndDeletionOperationIdWithDetails(30L, opId))
                .thenReturn(List.of(restorable, skipped));

        service.handleEntityRestored(new InfrastructureEntityRestoredEvent(
                UUID.randomUUID(), InfrastructureEntityType.HALL, 30L, opId, now
        ));

        verify(hallRepository).restoreById(30L, now);
        assertFalse(restorable.isDeleted());
        assertTrue(skipped.isDeleted());

        ArgumentCaptor<EventSessionUpdatedEvent> captor = ArgumentCaptor.forClass(EventSessionUpdatedEvent.class);
        verify(sessionEventPublisher, times(1)).publishSessionUpdated(captor.capture());
        assertEquals(500L, captor.getValue().eventSessionId());
        assertEquals(EventSessionStatus.SCHEDULED, captor.getValue().sessionStatus());
        assertFalse(captor.getValue().deleted());
        assertTrue(captor.getValue().isOpenableForSales());
    }

    @Test
    void handleEntityRestored_hall_skipsOverlappingSession() {
        UUID opId = UUID.randomUUID();
        Instant now = Instant.parse("2026-06-01T12:00:00Z");

        CitySnapshot city = new CitySnapshot(10L, "Moscow");
        VenueSnapshot venue = new VenueSnapshot(20L, "Arena", city, 100L);
        HallSnapshot hall = new HallSnapshot(30L, "Hall A", venue);

        Event activeEvent = new Event();
        activeEvent.setId(1L);
        activeEvent.setName("Active Show");
        EventSession overlapping = buildSession(502L, activeEvent, city, venue, hall);
        overlapping.markDeleted(opId);

        when(eventSessionRepository.findAllByHallIdAndDeletionOperationIdWithDetails(30L, opId))
                .thenReturn(List.of(overlapping));
        when(eventSessionRepository.existsOverlappingSessionExcludingId(
                30L, 502L, overlapping.getStartAt(), overlapping.getEndAt()
        )).thenReturn(true);

        service.handleEntityRestored(new InfrastructureEntityRestoredEvent(
                UUID.randomUUID(), InfrastructureEntityType.HALL, 30L, opId, now
        ));

        verify(hallRepository).restoreById(30L, now);
        assertTrue(overlapping.isDeleted());
        verifyNoInteractions(sessionEventPublisher);
    }

    private EventSession buildSession(
            Long id,
            Event event,
            CitySnapshot city,
            VenueSnapshot venue,
            HallSnapshot hall
    ) {
        EventSession session = new EventSession();
        session.setId(id);
        session.setEvent(event);
        session.setCity(city);
        session.setVenue(venue);
        session.setHall(hall);
        session.setOrganizationId(100L);
        session.setEventStatus(EventSessionStatus.SCHEDULED);
        session.setSalesStartAt(Instant.parse("2026-05-01T10:00:00Z"));
        session.setSalesEndAt(Instant.parse("2026-06-01T18:00:00Z"));
        session.setStartAt(Instant.parse("2026-06-01T19:00:00Z"));
        session.setEndAt(Instant.parse("2026-06-01T21:00:00Z"));
        return session;
    }
}
