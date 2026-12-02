package dev.kostya.ticketplatform.event.services;

import dev.kostya.ticketplatform.common.dto.base.PageModel;
import dev.kostya.ticketplatform.common.dto.base.Range;
import dev.kostya.ticketplatform.common.enums.DeletedViewFilter;
import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.events.session.EventSessionUpdatedEvent;
import dev.kostya.ticketplatform.common.exception.BadRequestException;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.exception.EntityNotDeletedException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.common.security.AccessGuard;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.event.dto.request.SessionCreateRequest;
import dev.kostya.ticketplatform.event.dto.request.SessionFilter;
import dev.kostya.ticketplatform.event.dto.request.SessionUpdateRequest;
import dev.kostya.ticketplatform.event.dto.response.SessionDetailsResponse;
import dev.kostya.ticketplatform.event.dto.response.SessionShortResponse;
import dev.kostya.ticketplatform.event.entity.Event;
import dev.kostya.ticketplatform.event.entity.EventSession;
import dev.kostya.ticketplatform.event.entity.HallSnapshot;
import dev.kostya.ticketplatform.event.enums.EventSessionStatus;
import dev.kostya.ticketplatform.event.events.EventSessionEventPublisher;
import dev.kostya.ticketplatform.event.mapper.SessionMapper;
import dev.kostya.ticketplatform.event.repositories.*;
import dev.kostya.ticketplatform.event.specifications.EventSessionSpecification;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.List;

@Service
@RequiredArgsConstructor
public class EventSessionServiceImpl implements EventSessionService {
    private final EventSessionRepository sessionRepository;
    private final EventRepository eventRepository;
    private final HallSnapshotRepository hallRepository;
    private final EventSessionEventPublisher sessionEventPublisher;
    private final SessionMapper sessionMapper;
    private final AccessGuard accessGuard;

    @Transactional(readOnly = true)
    @Override
    public PageModel<SessionShortResponse> getShortSessions(
            Range<Instant> dateFilter,
            Long eventId,
            Pageable pageable
    ) {
        Specification<EventSession> spec = EventSessionSpecification
                .filterByEventAndDateRange( eventId, dateFilter );

        Page<SessionShortResponse> page = sessionRepository
                .findAllShort( spec, pageable );

        return new PageModel<>( page );
    }

    @Transactional(readOnly = true)
    @Override
    public PageModel<SessionShortResponse> getSessionsByEvent(
            Long eventId,
            DeletedViewFilter deletedFilter,
            Pageable pageable
    ) {
        UserPrincipal principal = accessGuard.currentPrincipal();
        Specification<EventSession> spec = EventSessionSpecification
                .filterByEventAndDeleted( eventId, deletedFilter )
                .and( EventSessionSpecification.accessibleBy( principal, Permission.EVENT_READ ) );

        Page<SessionShortResponse> page = sessionRepository
                .findAllShort( spec, pageable );

        return new PageModel<>( page );
    }

    @Transactional(readOnly = true)
    @Override
    public PageModel<SessionDetailsResponse> getDetailedSessions(
            SessionFilter filter,
            Pageable pageable
    ) {
        UserPrincipal principal = accessGuard.currentPrincipal();
        Specification<EventSession> spec = EventSessionSpecification
                .filterBySessionFilter( filter )
                .and( EventSessionSpecification.accessibleBy( principal, Permission.EVENT_READ ) );

        Page<SessionDetailsResponse> page = sessionRepository
                .findAllDetails( spec, pageable );

        return new PageModel<>( page );
    }

    @Transactional(readOnly = true)
    @Override
    public List<LocalDate> getSessionDates(
            Long eventId,
            Range<Instant> dateFilter,
            Range<LocalTime> timeFilter,
            ZoneId timezone
    ) {
        Instant from = dateFilter != null ? dateFilter.from() : null;
        Instant to = dateFilter != null ? dateFilter.to() : null;

        List<Instant> dates;
        if (from != null && to != null) {
            dates = sessionRepository.findStartTimesByEventIdAndRange( eventId, from, to );
        } else if (from != null) {
            dates = sessionRepository.findStartTimesByEventIdAndStartAtFrom( eventId, from );
        } else if (to != null) {
            dates = sessionRepository.findStartTimesByEventIdAndStartAtTo( eventId, to );
        } else {
            dates = sessionRepository.findStartTimesByEventId( eventId );
        }

        return dates.stream()
                .map( instant -> instant.atZone( timezone ) )
                .filter( zdt -> isWithinTimeRange( zdt.toLocalTime(), timeFilter ) )
                .map( ZonedDateTime::toLocalDate )
                .distinct()
                .toList();
    }

    @Transactional
    @Override
    public SessionDetailsResponse create(SessionCreateRequest request) {
        Event event = eventRepository.findByIdAndDeletedAtIsNull( request.eventId() )
                .orElseThrow(() -> new EntityNotFoundException( "Event", request.eventId() ));

        HallSnapshot hall = hallRepository.findActiveWithHierarchy( request.hallId() )
                .orElseThrow(() -> new EntityNotFoundException( "Hall", request.hallId() ));

        accessGuard.requireVenuePermission(
                hall.getVenue().getOrganizationId(),
                hall.getVenue().getId(),
                Permission.EVENT_WRITE
        );

        EventSession session = sessionMapper.toEntity( request );
        validateSessionTimes(
                session.getSalesStartAt(),
                session.getSalesEndAt(),
                session.getStartAt(),
                session.getEndAt()
        );

        if (session.getEventStatus() != EventSessionStatus.CANCELLED
                && sessionRepository.existsOverlappingSession( hall.getId(), session.getStartAt(), session.getEndAt() )) {
            throw new ConflictException( "Hall already has an overlapping session in the specified time range" );
        }

        session.setEvent( event );
        session.setHall( hall );
        session.setVenue( hall.getVenue() );
        session.setCity( hall.getVenue().getCity() );
        session.setOrganizationId( hall.getVenue().getOrganizationId() );

        EventSession saved = sessionRepository.save( session );
        publishSessionUpdated( saved );

        return sessionMapper.toDetailsResponse( saved );
    }

    @Transactional
    @Override
    public SessionDetailsResponse update(Long id, SessionUpdateRequest request) {
        EventSession session = sessionRepository.findByIdWithDetails( id )
                .orElseThrow( () -> new EntityNotFoundException( "EventSession", id ) );

        accessGuard.requireVenuePermission(
                session.getOrganizationId(),
                session.getVenue().getId(),
                Permission.EVENT_WRITE
        );

        if (request.eventId() != null && !request.eventId().equals( session.getEvent().getId() )) {
            Event event = eventRepository.findByIdAndDeletedAtIsNull( request.eventId() )
                    .orElseThrow(() -> new EntityNotFoundException( "Event", request.eventId() ));
            session.setEvent( event );
        }

        sessionMapper.updateEntityFromDto( request, session );

        validateSessionTimes(
                session.getSalesStartAt(),
                session.getSalesEndAt(),
                session.getStartAt(),
                session.getEndAt()
        );

        if (session.isDeleted()) {
            return sessionMapper.toDetailsResponse( session );
        }

        if (session.getEventStatus() != EventSessionStatus.CANCELLED
                && sessionRepository.existsOverlappingSessionExcludingId(
                        session.getHall().getId(),
                        session.getId(),
                        session.getStartAt(),
                        session.getEndAt()
                )) {
            throw new ConflictException( "Hall already has an overlapping session in the specified time range" );
        }

        publishSessionUpdated( session );

        return sessionMapper.toDetailsResponse( session );
    }

    @Transactional
    @Override
    public void delete(Long id, boolean cascade) {
        EventSession session = sessionRepository.findByIdWithDetails( id )
                .orElseThrow( () -> new EntityNotFoundException( "EventSession", id ) );

        accessGuard.requireVenuePermission(
                session.getOrganizationId(),
                session.getVenue().getId(),
                Permission.EVENT_WRITE
        );

        if (session.isDeleted()) {
            return;
        }

        session.markDeleted();
        publishSessionUpdated( session, false );
    }

    @Transactional
    @Override
    public SessionDetailsResponse restore(Long id, boolean cascade) {
        EventSession session = sessionRepository.findByIdWithDetails( id )
                .orElseThrow( () -> new EntityNotFoundException( "EventSession", id ) );

        accessGuard.requireVenuePermission(
                session.getOrganizationId(),
                session.getVenue().getId(),
                Permission.EVENT_WRITE
        );

        if ( !session.isDeleted() ) {
            throw new EntityNotDeletedException( "EventSession", id );
        }

        if (session.getEvent().isDeleted()
                || session.getHall().isDeleted()
                || session.getVenue().isDeleted()
                || session.getCity().isDeleted()) {
            throw new ConflictException(
                    "Cannot restore session because its event, hall, venue, or city is deleted"
            );
        }

        if (session.getEventStatus() != EventSessionStatus.CANCELLED
                && sessionRepository.existsOverlappingSessionExcludingId(
                        session.getHall().getId(),
                        session.getId(),
                        session.getStartAt(),
                        session.getEndAt()
                )) {
            throw new ConflictException(
                    "Cannot restore session because it overlaps with an active session in the hall"
            );
        }

        session.restore();
        publishSessionUpdated( session );

        return sessionMapper.toDetailsResponse( session );
    }

    private void validateSessionTimes(
            Instant salesStartAt,
            Instant salesEndAt,
            Instant startAt,
            Instant endAt
    ) {
        if (salesStartAt == null || salesEndAt == null || startAt == null || endAt == null) {
            throw new BadRequestException( "Sales and session time boundaries must not be null" );
        }
        if (!salesStartAt.isBefore( salesEndAt )) {
            throw new BadRequestException( "salesTimeRange.from must be before salesTimeRange.to" );
        }
        if (!startAt.isBefore( endAt )) {
            throw new BadRequestException( "sessionTimeRange.from must be before sessionTimeRange.to" );
        }
        if (salesEndAt.isAfter( endAt )) {
            throw new BadRequestException( "Sales end time must not be after session end time" );
        }
    }

    private boolean isWithinTimeRange(
            LocalTime time,
            Range<LocalTime> timeFilter
    ) {
        if (timeFilter == null || (timeFilter.from() == null && timeFilter.to() == null)) {
            return true;
        }

        LocalTime from = timeFilter.from() != null ? timeFilter.from() : LocalTime.MIN;
        LocalTime to = timeFilter.to() != null ? timeFilter.to() : LocalTime.MAX;

        if (!from.isAfter( to )) {
            return !time.isBefore( from ) && !time.isAfter( to );
        }

        return !(time.isBefore( from ) && time.isAfter( to ));
    }

    private void publishSessionUpdated(EventSession session) {
        boolean scheduled = !session.isDeleted()
                && session.getEventStatus() == EventSessionStatus.SCHEDULED;

        publishSessionUpdated( session, scheduled );
    }

    private void publishSessionUpdated(EventSession session, boolean scheduled) {
        sessionEventPublisher.publishSessionUpdated(
                EventSessionUpdatedEvent.of(
                    session.getId(),
                    session.getOrganizationId(),
                    session.getVenue().getId(),
                    session.getEvent().getName(),
                    session.getVenue().getName(),
                    session.getHall().getName(),
                    scheduled,
                    session.getSalesStartAt(),
                    session.getSalesEndAt(),
                    session.getStartAt()
                )
        );
    }
}
