package dev.kostya.ticketplatform.event.services;

import dev.kostya.ticketplatform.common.dto.base.EntityReference;
import dev.kostya.ticketplatform.common.events.session.EventSessionUpdatedEvent;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.exception.EntityNotDeletedException;
import dev.kostya.ticketplatform.event.dto.request.EventCatalogFilter;
import dev.kostya.ticketplatform.event.dto.request.EventCreateRequest;
import dev.kostya.ticketplatform.event.dto.request.EventFilter;
import dev.kostya.ticketplatform.event.dto.request.EventUpdateRequest;
import dev.kostya.ticketplatform.event.dto.response.EventCatalogResponse;
import dev.kostya.ticketplatform.common.dto.base.PageModel;
import dev.kostya.ticketplatform.event.dto.response.EventDetailsResponse;
import dev.kostya.ticketplatform.event.entity.Event;
import dev.kostya.ticketplatform.common.enums.DeletedViewFilter;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.event.entity.EventSession;
import dev.kostya.ticketplatform.common.enums.EventSessionStatus;
import dev.kostya.ticketplatform.event.events.EventSessionEventPublisher;
import dev.kostya.ticketplatform.event.mapper.EventMapper;
import dev.kostya.ticketplatform.event.repositories.EventCatalogRepository;
import dev.kostya.ticketplatform.event.repositories.EventRepository;
import dev.kostya.ticketplatform.event.repositories.EventSessionRepository;
import dev.kostya.ticketplatform.event.specifications.EventSpecification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class EventServiceImpl implements EventService {
    private final EventRepository eventRepository;
    private final EventCatalogRepository catalogRepository;
    private final EventSessionRepository sessionRepository;
    private final EventSessionEventPublisher sessionEventPublisher;
    private final EventMapper eventMapper;

    @Transactional(readOnly = true)
    @Override
    public PageModel<EventCatalogResponse> getCatalog(
            Long cityId,
            EventCatalogFilter filter,
            Pageable pageable
    ) {
        Page<EventCatalogResponse> page = catalogRepository
                .findCatalogWithFilters(
                        cityId,
                        filter,
                        pageable
                );

        return new PageModel<>( page );
    }

    @Transactional(readOnly = true)
    @Override
    public PageModel<EntityReference<Event>> getReferences(
            String nameFilter,
            Pageable pageable
    ) {
        Page<EntityReference<Event>> page = eventRepository
                .findByNameContainingIgnoreCaseAndDeletedAtIsNull( nameFilter, pageable );

        return new PageModel<>( page );
    }

    @Transactional(readOnly = true)
    @Override
    public EventDetailsResponse getDetails(Long eventId) {
        return this.getDetails( eventId, null );
    }

    @Transactional(readOnly = true)
    @Override
    public EventDetailsResponse getDetails(
            Long eventId,
            DeletedViewFilter deletedFilter
    ) {
        Event event = (switch (deletedFilter) {
            case ALL -> eventRepository.findById( eventId );
            case DELETED_ONLY -> eventRepository.findByIdAndDeletedAtIsNotNull( eventId );
            case null, default -> eventRepository.findByIdAndDeletedAtIsNull( eventId );
        })
                .orElseThrow( () -> new EntityNotFoundException( "Event", eventId ) );

        return eventMapper.toDetailsResponse( event );
    }

    @Transactional(readOnly = true)
    @Override
    public PageModel<EventDetailsResponse> getEvents(
            EventFilter filter,
            Pageable pageable
    ) {
        Specification<Event> spec = EventSpecification.forFilter( filter );
        Page<Event> page = eventRepository.findAll( spec, pageable );

        return new PageModel<>(
                page,
                eventMapper::toDetailsResponseList
        );
    }

    @Transactional
    @Override
    public EventDetailsResponse create(EventCreateRequest request) {
        Event event = eventRepository.save( eventMapper.toEntity( request ) );
        return eventMapper.toDetailsResponse( event );
    }

    @Transactional
    @Override
    public EventDetailsResponse update(Long id, EventUpdateRequest request) {
        Event event = eventRepository.findById( id )
                .orElseThrow( () -> new EntityNotFoundException( "Event", id ) );

        String oldName = event.getName();
        eventMapper.updateEntityFromDto( request, event );

        if (event.isDeleted()) {
            return eventMapper.toDetailsResponse( event );
        }

        if (!Objects.equals(oldName, event.getName())) {
            sessionRepository.findAllActiveByEventIdWithDetails( id )
                    .forEach( this::publishSessionEvent );
        }

        return eventMapper.toDetailsResponse( event );
    }

    @Transactional
    @Override
    public void delete(Long id, boolean cascade) {
        Event event = eventRepository.findById( id )
                .orElseThrow( () -> new EntityNotFoundException( "Event", id ) );

        if (event.isDeleted()) {
            return;
        }

        if (!cascade
                && sessionRepository.existsByEventIdAndDeletedAtIsNull( id )) {
            throw new ConflictException("Event " + id + " has active sessions. Use cascade=true to delete.");
        }

        UUID operatorId = event.markDeleted();

        if (cascade) {
            List<EventSession> activeSessions = sessionRepository
                    .findAllActiveByEventIdWithDetails( id );
            activeSessions.forEach( session -> {
                session.markDeleted( operatorId );
                publishSessionEvent( session );
            });
        }
    }

    @Transactional
    @Override
    public EventDetailsResponse restore(Long id, boolean cascade) {
        Event event = eventRepository.findById( id )
                .orElseThrow( () -> new EntityNotFoundException( "Event", id ) );

        if ( !event.isDeleted() ) {
            throw new EntityNotDeletedException( "Event", id );
        }

        UUID operationId = event.restore();

        if (cascade && operationId != null) {
            List<EventSession> sessionsToRestore = sessionRepository
                    .findAllByDeletionOperationIdWithDetails( operationId );

            for (EventSession session : sessionsToRestore) {
                if (session.getHall().isDeleted()
                        || session.getVenue().isDeleted()
                        || session.getCity().isDeleted()) {
                    continue;
                }

                if (session.getEventStatus() != EventSessionStatus.CANCELLED
                        && sessionRepository.existsOverlappingSessionExcludingId(
                                session.getHall().getId(),
                                session.getId(),
                                session.getStartAt(),
                                session.getEndAt()
                        )) {
                    log.warn("Skipping restore of session {} for event {}: hall {} already has an overlapping session",
                            session.getId(), id, session.getHall().getId());
                    continue;
                }

                session.restore();
                publishSessionEvent(session);
            }
        }

        return eventMapper.toDetailsResponse( event );
    }

    private void publishSessionEvent(EventSession session) {
        sessionEventPublisher.publishSessionUpdated(
                EventSessionUpdatedEvent.of(
                        session.getId(),
                        session.getOrganizationId(),
                        session.getVenue().getId(),
                        session.getEvent().getName(),
                        session.getVenue().getName(),
                        session.getHall().getName(),
                        session.getEventStatus(),
                        session.isDeleted(),
                        session.getSalesStartAt(),
                        session.getSalesEndAt(),
                        session.getStartAt()
                )
        );
    }
}
