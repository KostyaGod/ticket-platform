package dev.kostya.ticketplatform.event.services;

import dev.kostya.ticketplatform.common.dto.base.EntityMetadata;
import dev.kostya.ticketplatform.common.enums.DeletedViewFilter;
import dev.kostya.ticketplatform.common.events.session.EventSessionUpdatedEvent;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.exception.EntityNotDeletedException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.event.dto.request.EventCreateRequest;
import dev.kostya.ticketplatform.event.dto.request.EventUpdateRequest;
import dev.kostya.ticketplatform.event.dto.response.EventDetailsResponse;
import dev.kostya.ticketplatform.event.entity.*;
import dev.kostya.ticketplatform.common.enums.EventSessionStatus;
import dev.kostya.ticketplatform.event.events.EventSessionEventPublisher;
import dev.kostya.ticketplatform.event.mapper.EventMapper;
import dev.kostya.ticketplatform.event.repositories.EventCatalogRepository;
import dev.kostya.ticketplatform.event.repositories.EventRepository;
import dev.kostya.ticketplatform.event.repositories.EventSessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EventServiceImplTest {

    @Mock
    private EventRepository eventRepository;
    @Mock
    private EventCatalogRepository catalogRepository;
    @Mock
    private EventSessionRepository sessionRepository;
    @Mock
    private EventSessionEventPublisher sessionEventPublisher;
    @Mock
    private EventMapper eventMapper;

    @InjectMocks
    private EventServiceImpl eventService;

    private Event event;
    private EventDetailsResponse detailsResponse;
    private CitySnapshot city;
    private VenueSnapshot venue;
    private HallSnapshot hall;
    private EventSession session;

    @BeforeEach
    void setUp() {
        event = new Event();
        event.setId(1L);
        event.setName("Rock Fest");
        event.setDuration(120);

        detailsResponse = new EventDetailsResponse(
                1L, "Rock Fest", "Live concert", 120, "Music", 16, "LiveOrg",
                LocalDate.of(2026, 6, 1), new EntityMetadata<>(event)
        );

        city = new CitySnapshot(10L, "Moscow");
        venue = new VenueSnapshot(20L, "Arena", city, 100L);
        hall = new HallSnapshot(30L, "Main Hall", venue);

        session = new EventSession();
        session.setId(500L);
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
    }

    @Test
    void getDetails_selectsRepositoryMethodByDeletedFilter() {
        when(eventRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(event));
        when(eventRepository.findById(1L)).thenReturn(Optional.of(event));
        when(eventRepository.findByIdAndDeletedAtIsNotNull(1L)).thenReturn(Optional.of(event));
        when(eventMapper.toDetailsResponse(event)).thenReturn(detailsResponse);

        assertSame(detailsResponse, eventService.getDetails(1L));
        assertSame(detailsResponse, eventService.getDetails(1L, DeletedViewFilter.ALL));
        assertSame(detailsResponse, eventService.getDetails(1L, DeletedViewFilter.DELETED_ONLY));

        verify(eventRepository).findByIdAndDeletedAtIsNull(1L);
        verify(eventRepository).findById(1L);
        verify(eventRepository).findByIdAndDeletedAtIsNotNull(1L);
    }

    @Test
    void getDetails_notFound_throwsEntityNotFoundException() {
        when(eventRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> eventService.getDetails(1L));
    }

    @Test
    void create_savesAndMapsEvent() {
        EventCreateRequest request = new EventCreateRequest(
                "Rock Fest", "Live concert", 120, "Music", 16, "LiveOrg", LocalDate.of(2026, 6, 1)
        );
        when(eventMapper.toEntity(request)).thenReturn(event);
        when(eventRepository.save(event)).thenReturn(event);
        when(eventMapper.toDetailsResponse(event)).thenReturn(detailsResponse);

        assertSame(detailsResponse, eventService.create(request));
    }

    @Test
    void update_nameChanged_publishesUpdatedEventForActiveSessions() {
        EventUpdateRequest request = new EventUpdateRequest(
                "Rock Fest 2026", null, null, null, null, null, null, null
        );
        when(eventRepository.findById(1L)).thenReturn(Optional.of(event));
        doAnswer(inv -> {
            event.setName("Rock Fest 2026");
            return null;
        }).when(eventMapper).updateEntityFromDto(request, event);
        when(sessionRepository.findAllActiveByEventIdWithDetails(1L)).thenReturn(List.of(session));
        when(eventMapper.toDetailsResponse(event)).thenReturn(detailsResponse);

        eventService.update(1L, request);

        ArgumentCaptor<EventSessionUpdatedEvent> captor = ArgumentCaptor.forClass(EventSessionUpdatedEvent.class);
        verify(sessionEventPublisher).publishSessionUpdated(captor.capture());
        assertEquals("Rock Fest 2026", captor.getValue().eventName());
        assertEquals(EventSessionStatus.SCHEDULED, captor.getValue().sessionStatus());
        assertFalse(captor.getValue().deleted());
        assertTrue(captor.getValue().isOpenableForSales());
    }

    @Test
    void update_nameUnchanged_doesNotPublishSessionEvents() {
        EventUpdateRequest request = new EventUpdateRequest(
                null, "New description", null, null, null, null, null, null
        );
        when(eventRepository.findById(1L)).thenReturn(Optional.of(event));
        when(eventMapper.toDetailsResponse(event)).thenReturn(detailsResponse);

        eventService.update(1L, request);

        verifyNoInteractions(sessionRepository, sessionEventPublisher);
    }

    @Test
    void delete_nonCascadeWithActiveSessions_throwsConflictException() {
        when(eventRepository.findById(1L)).thenReturn(Optional.of(event));
        when(sessionRepository.existsByEventIdAndDeletedAtIsNull(1L)).thenReturn(true);

        assertThrows(ConflictException.class, () -> eventService.delete(1L, false));
        assertFalse(event.isDeleted());
    }

    @Test
    void delete_cascadeTrue_softDeletesSessionsAndPublishesScheduledFalse() {
        when(eventRepository.findById(1L)).thenReturn(Optional.of(event));
        when(sessionRepository.findAllActiveByEventIdWithDetails(1L)).thenReturn(List.of(session));

        eventService.delete(1L, true);

        assertTrue(event.isDeleted());
        assertTrue(session.isDeleted());
        assertEquals(event.getDeletionOperationId(), session.getDeletionOperationId());

        ArgumentCaptor<EventSessionUpdatedEvent> captor = ArgumentCaptor.forClass(EventSessionUpdatedEvent.class);
        verify(sessionEventPublisher).publishSessionUpdated(captor.capture());
        assertTrue(captor.getValue().deleted());
        assertFalse(captor.getValue().isOpenableForSales());
        assertEquals(500L, captor.getValue().eventSessionId());
    }

    @Test
    void restore_cascadeTrue_restoresOnlySessionsWithActiveInfrastructure() {
        UUID opId = event.markDeleted();
        session.markDeleted(opId);

        HallSnapshot deletedHall = new HallSnapshot(31L, "Closed Hall", venue);
        deletedHall.markDeleted();
        EventSession skippedSession = new EventSession();
        skippedSession.setId(501L);
        skippedSession.setEvent(event);
        skippedSession.setCity(city);
        skippedSession.setVenue(venue);
        skippedSession.setHall(deletedHall);
        skippedSession.setOrganizationId(100L);
        skippedSession.setEventStatus(EventSessionStatus.SCHEDULED);
        skippedSession.markDeleted(opId);

        when(eventRepository.findById(1L)).thenReturn(Optional.of(event));
        when(sessionRepository.findAllByDeletionOperationIdWithDetails(opId))
                .thenReturn(List.of(session, skippedSession));
        when(eventMapper.toDetailsResponse(event)).thenReturn(detailsResponse);

        eventService.restore(1L, true);

        assertFalse(event.isDeleted());
        assertFalse(session.isDeleted());
        assertTrue(skippedSession.isDeleted());

        ArgumentCaptor<EventSessionUpdatedEvent> captor = ArgumentCaptor.forClass(EventSessionUpdatedEvent.class);
        verify(sessionEventPublisher, times(1)).publishSessionUpdated(captor.capture());
        assertEquals(500L, captor.getValue().eventSessionId());
        assertEquals(EventSessionStatus.SCHEDULED, captor.getValue().sessionStatus());
        assertFalse(captor.getValue().deleted());
        assertTrue(captor.getValue().isOpenableForSales());
    }

    @Test
    void restore_cascadeTrue_skipsOverlappingSessions() {
        UUID opId = event.markDeleted();
        session.markDeleted(opId);

        EventSession overlappingSession = new EventSession();
        overlappingSession.setId(502L);
        overlappingSession.setEvent(event);
        overlappingSession.setCity(city);
        overlappingSession.setVenue(venue);
        overlappingSession.setHall(hall);
        overlappingSession.setOrganizationId(100L);
        overlappingSession.setEventStatus(EventSessionStatus.SCHEDULED);
        overlappingSession.setStartAt(Instant.parse("2026-06-02T19:00:00Z"));
        overlappingSession.setEndAt(Instant.parse("2026-06-02T21:00:00Z"));
        overlappingSession.markDeleted(opId);

        when(eventRepository.findById(1L)).thenReturn(Optional.of(event));
        when(sessionRepository.findAllByDeletionOperationIdWithDetails(opId))
                .thenReturn(List.of(session, overlappingSession));
        when(sessionRepository.existsOverlappingSessionExcludingId(
                hall.getId(), session.getId(), session.getStartAt(), session.getEndAt()
        )).thenReturn(false);
        when(sessionRepository.existsOverlappingSessionExcludingId(
                hall.getId(), overlappingSession.getId(), overlappingSession.getStartAt(), overlappingSession.getEndAt()
        )).thenReturn(true);
        when(eventMapper.toDetailsResponse(event)).thenReturn(detailsResponse);

        eventService.restore(1L, true);

        assertFalse(event.isDeleted());
        assertFalse(session.isDeleted());
        assertTrue(overlappingSession.isDeleted());

        ArgumentCaptor<EventSessionUpdatedEvent> captor = ArgumentCaptor.forClass(EventSessionUpdatedEvent.class);
        verify(sessionEventPublisher, times(1)).publishSessionUpdated(captor.capture());
        assertEquals(500L, captor.getValue().eventSessionId());
    }

    @Test
    void restore_notDeleted_throwsEntityNotDeletedException() {
        when(eventRepository.findById(1L)).thenReturn(Optional.of(event));

        assertThrows(EntityNotDeletedException.class, () -> eventService.restore(1L, true));
    }
}
