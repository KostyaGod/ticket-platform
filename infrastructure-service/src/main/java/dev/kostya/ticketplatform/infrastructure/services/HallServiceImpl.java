package dev.kostya.ticketplatform.infrastructure.services;

import dev.kostya.ticketplatform.common.dto.base.EntityReference;
import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.events.infrastructure.*;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.security.AccessGuard;
import dev.kostya.ticketplatform.infrastructure.dto.request.HallCreateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.request.HallFilter;
import dev.kostya.ticketplatform.infrastructure.dto.request.HallUpdateRequest;
import dev.kostya.ticketplatform.common.dto.base.PageModel;
import dev.kostya.ticketplatform.infrastructure.dto.response.HallDetailsResponse;
import dev.kostya.ticketplatform.infrastructure.dto.response.HallWithChildrenResponse;
import dev.kostya.ticketplatform.infrastructure.entity.Hall;
import dev.kostya.ticketplatform.infrastructure.entity.Venue;
import dev.kostya.ticketplatform.common.exception.EntityNotDeletedException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.infrastructure.integration.events.InfrastructureEventPublisher;
import dev.kostya.ticketplatform.infrastructure.mapper.HallMapper;
import dev.kostya.ticketplatform.infrastructure.repositories.HallRepository;
import dev.kostya.ticketplatform.infrastructure.repositories.SeatRepository;
import dev.kostya.ticketplatform.infrastructure.repositories.VenueRepository;
import dev.kostya.ticketplatform.infrastructure.specifications.HallSpecification;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class HallServiceImpl implements HallService {
    private final VenueRepository venueRepository;
    private final HallRepository hallRepository;
    private final SeatRepository seatRepository;
    private final AccessGuard accessGuard;

    private final InfrastructureEventPublisher eventPublisher;
    private final HallMapper hallMapper;

    @Transactional(readOnly = true)
    @Override
    public PageModel<EntityReference<Hall>> getReferences(
            String nameFilter,
            Pageable pageable
    ) {
        Page<EntityReference<Hall>> page = hallRepository
                .findByNameContainingIgnoreCaseAndDeletedAtIsNull( nameFilter, pageable );

        return new PageModel<>( page );
    }

    @Transactional(readOnly = true)
    @Override
    public HallWithChildrenResponse getHall(Long hallId) {
        Hall hall = hallRepository.findById( hallId )
                .orElseThrow( () -> new EntityNotFoundException( "Hall", hallId ) );

        accessGuard.requireVenuePermission(
                hall.getVenue().getOrganizationId(),
                hall.getVenue().getId(),
                Permission.INFRASTRUCTURE_READ
        );

        return hallMapper.toWithChildrenResponse( hall );
    }

    @Transactional(readOnly = true)
    @Override
    public PageModel<HallDetailsResponse> getHalls(
            HallFilter filter,
            Pageable pageable
    ) {
        Specification<Hall> spec = Specification.allOf(
                HallSpecification.filterByHallFilter(filter),
                HallSpecification.accessibleBy(accessGuard.currentPrincipal(), Permission.INFRASTRUCTURE_READ)
        );
        Page<Hall> page = hallRepository.findAll( spec, pageable );

        return new PageModel<>(
                page,
                hallMapper::toDetailsResponseList
        );
    }

    @Transactional
    @Override
    public HallDetailsResponse create(HallCreateRequest request) {
        Venue venue = venueRepository.findByIdAndDeletedAtIsNull( request.venueId() )
                .orElseThrow( () -> new EntityNotFoundException( "Venue", request.venueId() ) );

        accessGuard.requireVenuePermission(
                venue.getOrganizationId(),
                venue.getId(),
                Permission.INFRASTRUCTURE_WRITE
        );

        Hall entity = hallMapper.toEntity( request );
        entity.setVenue( venue );

        Hall hall = hallRepository.save( entity );
        eventPublisher.publishHallSynced(
                HallSyncedEvent.of( hall.getId(), hall.getVenueId(), hall.getName() )
        );

        return hallMapper.toDetailsResponse( hall );
    }

    @Transactional
    @Override
    public HallDetailsResponse update(Long id, HallUpdateRequest request) {
        Hall hall = hallRepository.findById( id )
                .orElseThrow( () -> new EntityNotFoundException( "Hall", id ) );

        accessGuard.requireVenuePermission(
                hall.getVenue().getOrganizationId(),
                hall.getVenue().getId(),
                Permission.INFRASTRUCTURE_WRITE
        );

        String oldName = hall.getName();
        Long oldVenueId = hall.getVenueId();

        if (request.venueId() != null && !request.venueId().equals( oldVenueId )) {
            Venue venue;
            if (!hall.isDeleted()) {
                venue = venueRepository.findByIdAndDeletedAtIsNull( request.venueId() )
                        .orElseThrow(() -> new EntityNotFoundException("Venue", request.venueId()));
            } else {
                venue = venueRepository.findById( request.venueId() )
                        .orElseThrow(() -> new EntityNotFoundException("Venue", request.venueId()));
            }

            accessGuard.requireVenuePermission(
                    venue.getOrganizationId(),
                    venue.getId(),
                    Permission.INFRASTRUCTURE_WRITE
            );

            hall.setVenue( venue );
        }

        hallMapper.updateEntityFromDto( request, hall );

        if (hall.isDeleted()) {
            return hallMapper.toDetailsResponse( hall );
        }

        if (!Objects.equals(oldName, hall.getName())
                || !Objects.equals(oldVenueId, hall.getVenueId())) {
            eventPublisher.publishHallSynced(
                    HallSyncedEvent.of( hall.getId(), hall.getVenueId(), hall.getName() )
            );
        }

        return hallMapper.toDetailsResponse( hall );
    }

    @Transactional
    @Override
    public void delete(Long id, boolean cascade) {
        Hall hall = hallRepository.findById( id )
                .orElseThrow( () -> new EntityNotFoundException( "Hall", id ) );

        accessGuard.requireVenuePermission(
                hall.getVenue().getOrganizationId(),
                hall.getVenue().getId(),
                Permission.INFRASTRUCTURE_WRITE
        );

        if (hall.isDeleted()) {
            return;
        }

        if (!cascade && seatRepository.existsByHallIdAndDeletedAtIsNull( id )) {
            throw new ConflictException("Hall " + id + " has active seats. Use cascade=true to delete.");
        }

        UUID operationId = hall.markDeleted();
        Instant now = Instant.now();

        if (cascade) {
            seatRepository.softDeleteActiveByHallId( id, operationId, now );
        }

        eventPublisher.publishEntityDeleted(
                InfrastructureEntityDeletedEvent.of(
                        InfrastructureEntityType.HALL, id, operationId
                )
        );
    }

    @Transactional
    @Override
    public HallDetailsResponse restore(Long id, boolean cascade) {
        Hall hall = hallRepository.findById(id)
                .orElseThrow( () -> new EntityNotFoundException( "Hall", id ) );

        accessGuard.requireVenuePermission(
                hall.getVenue().getOrganizationId(),
                hall.getVenue().getId(),
                Permission.INFRASTRUCTURE_WRITE
        );

        if ( !hall.isDeleted() ) {
            throw new EntityNotDeletedException("Hall", id);
        } else if ( hall.getVenue().isDeleted() ) {
            throw new ConflictException("Cannot restore Hall " + id +
                    " because its associated Venue " + hall.getVenue().getId() + " has been deleted");
        }

        UUID operationId = hall.restore();
        Instant now = Instant.now();

        if (cascade && operationId != null) {
            seatRepository.restoreByOperationId( operationId, now );
        }

        eventPublisher.publishEntityRestored(
                InfrastructureEntityRestoredEvent.of(
                        InfrastructureEntityType.HALL, id, operationId
                )
        );

        return hallMapper.toDetailsResponse( hall );
    }
}
