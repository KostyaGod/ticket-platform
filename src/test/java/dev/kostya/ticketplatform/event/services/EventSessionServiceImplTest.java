package dev.kostya.ticketplatform.event.services;

import dev.kostya.ticketplatform.common.dto.base.EntityMetadata;
import dev.kostya.ticketplatform.common.dto.base.EntityReference;
import dev.kostya.ticketplatform.common.dto.base.Range;
import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.events.session.EventSessionUpdatedEvent;
import dev.kostya.ticketplatform.common.exception.BadRequestException;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.exception.EntityNotDeletedException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.common.security.AccessGuard;
import dev.kostya.ticketplatform.event.dto.request.SessionCreateRequest;
import dev.kostya.ticketplatform.event.dto.request.SessionUpdateRequest;
import dev.kostya.ticketplatform.event.dto.response.SessionDetailsResponse;
import dev.kostya.ticketplatform.event.entity.*;
import dev.kostya.ticketplatform.common.enums.EventSessionStatus;
import dev.kostya.ticketplatform.event.events.EventSessionEventPublisher;
import dev.kostya.ticketplatform.event.mapper.SessionMapper;
import dev.kostya.ticketplatform.event.repositories.EventRepository;
import dev.kostya.ticketplatform.event.repositories.EventSessionRepository;
import dev.kostya.ticketplatform.event.repositories.HallSnapshotRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.*;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EventSessionServiceImplTest {

    @Mock
    private EventSessionRepository sessionRepository;
    @Mock
    private EventRepository eventRepository;
    @Mock
    private HallSnapshotRepository hallRepository;
    @Mock
    private EventSessionEventPublisher sessionEventPublisher;
    @Mock
    private SessionMapper sessionMapper;
    @Mock
    private AccessGuard accessGuard;

    @InjectMocks
    private EventSessionServiceImpl sessionService;

    private Event event;
    private CitySnapshot city;
    private VenueSnapshot venue;
    private HallSnapshot hall;
    private EventSession session;
    private SessionDetailsResponse response;

    private final Instant salesStart = Instant.parse("2026-05-01T10:00:00Z");
    private final Instant salesEnd = Instant.parse("2026-06-01T18:00:00Z");
    private final Instant sessionStart = Instant.parse("2026-06-01T19:00:00Z");
    private final Instant sessionEnd = Instant.parse("2026-06-01T21:00:00Z");

    @BeforeEach
    void setUp() {
        event = new Event();
        event.setId(1L);
        event.setName("Jazz Night");

        city = new CitySnapshot(10L, "Moscow");
        venue = new VenueSnapshot(20L, "Jazz Club", city, 100L);
        hall = new HallSnapshot(30L, "Hall A", venue);

        session = new EventSession();
        session.setId(500L);
        session.setEvent(event);
        session.setCity(city);
        session.setVenue(venue);
        session.setHall(hall);
        session.setOrganizationId(100L);
        session.setEventStatus(EventSessionStatus.SCHEDULED);
        session.setSalesStartAt(salesStart);
        session.setSalesEndAt(salesEnd);
        session.setStartAt(sessionStart);
        session.setEndAt(sessionEnd);

        response = new SessionDetailsResponse(
                500L,
                new EntityReference<>(1L, "Jazz Night"),
                new EntityReference<>(30L, "Hall A"),
                new EntityReference<>(20L, "Jazz Club"),
                new EntityReference<>(10L, "Moscow"),
                100L,
                EventSessionStatus.SCHEDULED,
                salesStart,
                salesEnd,
                sessionStart,
                sessionEnd,
                new EntityMetadata<>(session)
        );
    }

    @Test
    void create_success_validatesPermissionSetsHierarchyAndPublishesEvent() {
        SessionCreateRequest request = new SessionCreateRequest(
                1L, 30L, EventSessionStatus.SCHEDULED,
                new Range<>(salesStart, salesEnd),
                new Range<>(sessionStart, sessionEnd)
        );
        EventSession mapped = new EventSession();
        mapped.setId(500L);
        mapped.setEventStatus(EventSessionStatus.SCHEDULED);
        mapped.setSalesStartAt(salesStart);
        mapped.setSalesEndAt(salesEnd);
        mapped.setStartAt(sessionStart);
        mapped.setEndAt(sessionEnd);

        when(eventRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(event));
        when(hallRepository.findActiveWithHierarchy(30L)).thenReturn(Optional.of(hall));
        when(sessionMapper.toEntity(request)).thenReturn(mapped);
        when(sessionRepository.existsOverlappingSession(30L, sessionStart, sessionEnd)).thenReturn(false);
        when(sessionRepository.save(mapped)).thenReturn(mapped);
        when(sessionMapper.toDetailsResponse(mapped)).thenReturn(response);

        SessionDetailsResponse result = sessionService.create(request);

        assertSame(response, result);
        verify(accessGuard).requireVenuePermission(100L, 20L, Permission.EVENT_WRITE);
        assertSame(event, mapped.getEvent());
        assertSame(hall, mapped.getHall());
        assertSame(venue, mapped.getVenue());
        assertSame(city, mapped.getCity());
        assertEquals(100L, mapped.getOrganizationId());

        ArgumentCaptor<EventSessionUpdatedEvent> captor = ArgumentCaptor.forClass(EventSessionUpdatedEvent.class);
        verify(sessionEventPublisher).publishSessionUpdated(captor.capture());
        assertEquals(EventSessionStatus.SCHEDULED, captor.getValue().sessionStatus());
        assertFalse(captor.getValue().deleted());
        assertTrue(captor.getValue().isOpenableForSales());;
        assertEquals(500L, captor.getValue().eventSessionId());
    }

    @Test
    void create_invalidTimeRange_salesEndAfterSessionEnd_throwsBadRequestException() {
        SessionCreateRequest request = new SessionCreateRequest(
                1L, 30L, EventSessionStatus.SCHEDULED,
                new Range<>(salesStart, sessionEnd.plusSeconds(60)),
                new Range<>(sessionStart, sessionEnd)
        );
        EventSession mapped = new EventSession();
        mapped.setEventStatus(EventSessionStatus.SCHEDULED);
        mapped.setSalesStartAt(salesStart);
        mapped.setSalesEndAt(sessionEnd.plusSeconds(60));
        mapped.setStartAt(sessionStart);
        mapped.setEndAt(sessionEnd);

        when(eventRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(event));
        when(hallRepository.findActiveWithHierarchy(30L)).thenReturn(Optional.of(hall));
        when(sessionMapper.toEntity(request)).thenReturn(mapped);

        assertThrows(BadRequestException.class, () -> sessionService.create(request));
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void create_overlappingSession_throwsConflictException() {
        SessionCreateRequest request = new SessionCreateRequest(
                1L, 30L, EventSessionStatus.SCHEDULED,
                new Range<>(salesStart, salesEnd),
                new Range<>(sessionStart, sessionEnd)
        );
        EventSession mapped = new EventSession();
        mapped.setEventStatus(EventSessionStatus.SCHEDULED);
        mapped.setSalesStartAt(salesStart);
        mapped.setSalesEndAt(salesEnd);
        mapped.setStartAt(sessionStart);
        mapped.setEndAt(sessionEnd);

        when(eventRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(event));
        when(hallRepository.findActiveWithHierarchy(30L)).thenReturn(Optional.of(hall));
        when(sessionMapper.toEntity(request)).thenReturn(mapped);
        when(sessionRepository.existsOverlappingSession(30L, sessionStart, sessionEnd)).thenReturn(true);

        assertThrows(ConflictException.class, () -> sessionService.create(request));
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void update_eventChanged_replacesEventReferenceAndPublishesEvent() {
        Event newEvent = new Event();
        newEvent.setId(2L);
        newEvent.setName("Blues Evening");

        SessionUpdateRequest request = new SessionUpdateRequest(2L, null, null, null);

        when(sessionRepository.findByIdWithDetails(500L)).thenReturn(Optional.of(session));
        when(eventRepository.findByIdAndDeletedAtIsNull(2L)).thenReturn(Optional.of(newEvent));
        when(sessionRepository.existsOverlappingSessionExcludingId(30L, 500L, sessionStart, sessionEnd))
                .thenReturn(false);
        when(sessionMapper.toDetailsResponse(session)).thenReturn(response);

        sessionService.update(500L, request);

        assertSame(newEvent, session.getEvent());
        verify(accessGuard).requireVenuePermission(100L, 20L, Permission.EVENT_WRITE);
        ArgumentCaptor<EventSessionUpdatedEvent> captor = ArgumentCaptor.forClass(EventSessionUpdatedEvent.class);
        verify(sessionEventPublisher).publishSessionUpdated(captor.capture());
        assertEquals("Blues Evening", captor.getValue().eventName());
    }

    @Test
    void delete_activeSession_marksDeletedAndPublishesScheduledFalse() {
        when(sessionRepository.findByIdWithDetails(500L)).thenReturn(Optional.of(session));

        sessionService.delete(500L, false);

        assertTrue(session.isDeleted());
        verify(accessGuard).requireVenuePermission(100L, 20L, Permission.EVENT_WRITE);
        ArgumentCaptor<EventSessionUpdatedEvent> captor = ArgumentCaptor.forClass(EventSessionUpdatedEvent.class);
        verify(sessionEventPublisher).publishSessionUpdated(captor.capture());
        assertTrue(captor.getValue().deleted());
        assertFalse(captor.getValue().isOpenableForSales());
    }

    @Test
    void restore_parentHallDeleted_throwsConflictException() {
        session.markDeleted();
        hall.markDeleted();
        when(sessionRepository.findByIdWithDetails(500L)).thenReturn(Optional.of(session));

        assertThrows(ConflictException.class, () -> sessionService.restore(500L, false));
        assertTrue(session.isDeleted());
    }

    @Test
    void restore_overlappingActiveSession_throwsConflictException() {
        session.markDeleted();
        when(sessionRepository.findByIdWithDetails(500L)).thenReturn(Optional.of(session));
        when(sessionRepository.existsOverlappingSessionExcludingId(30L, 500L, sessionStart, sessionEnd))
                .thenReturn(true);

        assertThrows(ConflictException.class, () -> sessionService.restore(500L, false));
        assertTrue(session.isDeleted());
    }

    @Test
    void restore_notDeleted_throwsEntityNotDeletedException() {
        when(sessionRepository.findByIdWithDetails(500L)).thenReturn(Optional.of(session));

        assertThrows(EntityNotDeletedException.class, () -> sessionService.restore(500L, false));
    }

    @Test
    void restore_success_restoresAndPublishesScheduledTrue() {
        session.markDeleted();
        when(sessionRepository.findByIdWithDetails(500L)).thenReturn(Optional.of(session));
        when(sessionRepository.existsOverlappingSessionExcludingId(30L, 500L, sessionStart, sessionEnd))
                .thenReturn(false);
        when(sessionMapper.toDetailsResponse(session)).thenReturn(response);

        SessionDetailsResponse result = sessionService.restore(500L, false);

        assertSame(response, result);
        assertFalse(session.isDeleted());
        ArgumentCaptor<EventSessionUpdatedEvent> captor = ArgumentCaptor.forClass(EventSessionUpdatedEvent.class);
        verify(sessionEventPublisher).publishSessionUpdated(captor.capture());
        assertEquals(EventSessionStatus.SCHEDULED, captor.getValue().sessionStatus());
        assertFalse(captor.getValue().deleted());
        assertTrue(captor.getValue().isOpenableForSales());;
    }

    @Test
    void getSessionDates_appliesTimezoneTimeFilterAndDeduplicates() {
        ZoneId moscow = ZoneId.of("Europe/Moscow"); // UTC+3
        Instant t1 = Instant.parse("2026-06-01T16:00:00Z"); // 19:00 MSK -> match (June 1)
        Instant t2 = Instant.parse("2026-06-01T17:30:00Z"); // 20:30 MSK -> match (same date June 1)
        Instant t3 = Instant.parse("2026-06-02T09:00:00Z"); // 12:00 MSK -> filtered out
        Instant t4 = Instant.parse("2026-06-02T21:30:00Z"); // 00:30 MSK on June 3 -> filtered out

        Range<Instant> dateRange = new Range<>(
                Instant.parse("2026-06-01T00:00:00Z"),
                Instant.parse("2026-06-03T00:00:00Z")
        );
        Range<LocalTime> eveningFilter = new Range<>(LocalTime.of(18, 0), LocalTime.of(22, 0));

        when(sessionRepository.findStartTimesByEventIdAndRange(1L, dateRange.from(), dateRange.to()))
                .thenReturn(List.of(t1, t2, t3, t4));

        List<LocalDate> dates = sessionService.getSessionDates(1L, dateRange, eveningFilter, moscow);

        assertEquals(List.of(LocalDate.of(2026, 6, 1)), dates);
    }

    @Test
    void getSessionDates_overnightTimeFilter_matchesLateAndEarlyHours() {
        ZoneId utc = ZoneOffset.UTC;
        Instant late = Instant.parse("2026-06-01T23:00:00Z");
        Instant early = Instant.parse("2026-06-02T01:30:00Z");
        Instant midday = Instant.parse("2026-06-02T12:00:00Z");

        when(sessionRepository.findStartTimesByEventId(1L)).thenReturn(List.of(late, early, midday));

        Range<LocalTime> overnight = new Range<>(LocalTime.of(22, 0), LocalTime.of(2, 0));
        List<LocalDate> dates = sessionService.getSessionDates(1L, null, overnight, utc);

        assertEquals(List.of(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 2)), dates);
    }

    @Test
    void create_hallNotFound_throwsEntityNotFoundException() {
        SessionCreateRequest request = new SessionCreateRequest(
                1L, 999L, EventSessionStatus.SCHEDULED,
                new Range<>(salesStart, salesEnd),
                new Range<>(sessionStart, sessionEnd)
        );
        when(eventRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(event));
        when(hallRepository.findActiveWithHierarchy(999L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> sessionService.create(request));
    }
}
