package dev.kostya.ticketplatform.infrastructure.services;

import dev.kostya.ticketplatform.common.dto.base.EntityReference;
import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityDeletedEvent;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityRestoredEvent;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityType;
import dev.kostya.ticketplatform.common.events.infrastructure.VenueSyncedEvent;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.security.AccessGuard;
import dev.kostya.ticketplatform.infrastructure.dto.request.VenueCreateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.request.VenueFilter;
import dev.kostya.ticketplatform.infrastructure.dto.request.VenueUpdateRequest;
import dev.kostya.ticketplatform.common.dto.base.PageModel;
import dev.kostya.ticketplatform.infrastructure.dto.response.VenueDetailsResponse;
import dev.kostya.ticketplatform.infrastructure.dto.response.VenueWithChildrenResponse;
import dev.kostya.ticketplatform.infrastructure.entity.City;
import dev.kostya.ticketplatform.infrastructure.entity.Venue;
import dev.kostya.ticketplatform.common.exception.EntityNotDeletedException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.infrastructure.integration.events.InfrastructureEventPublisher;
import dev.kostya.ticketplatform.infrastructure.mapper.VenueMapper;
import dev.kostya.ticketplatform.infrastructure.repositories.CityRepository;
import dev.kostya.ticketplatform.infrastructure.repositories.HallRepository;
import dev.kostya.ticketplatform.infrastructure.repositories.SeatRepository;
import dev.kostya.ticketplatform.infrastructure.repositories.VenueRepository;
import dev.kostya.ticketplatform.infrastructure.specifications.VenueSpecification;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class VenueServiceImpl implements VenueService {
    private final CityRepository cityRepository;
    private final VenueRepository venueRepository;
    private final HallRepository hallRepository;
    private final SeatRepository seatRepository;
    private final AccessGuard accessGuard;

    private final InfrastructureEventPublisher eventPublisher;
    private final VenueMapper venueMapper;

    @Transactional(readOnly = true)
    @Override
    public PageModel<EntityReference<Venue>> getReferences(
            String nameFilter,
            Pageable pageable
    ) {
        Page<EntityReference<Venue>> page = venueRepository
                .findByNameContainingIgnoreCaseAndDeletedAtIsNull( nameFilter, pageable );

        return new PageModel<>( page );
    }

    @Transactional(readOnly = true)
    @Override
    public VenueWithChildrenResponse getVenue(Long venueId) {
        Venue venue = venueRepository.findById( venueId )
                .orElseThrow( () -> new EntityNotFoundException( "Venue", venueId ) );

        accessGuard.requireVenuePermission(
                venue.getOrganizationId(),
                venue.getId(),
                Permission.INFRASTRUCTURE_READ
        );

        return venueMapper.toWithChildrenResponse( venue );
    }

    @Transactional(readOnly = true)
    @Override
    public PageModel<VenueDetailsResponse> getVenues(
            VenueFilter filter,
            Pageable pageable
    ) {
        Specification<Venue> spec = Specification.allOf(
                VenueSpecification.filterByVenueFilter( filter ),
                VenueSpecification.accessibleBy(accessGuard.currentPrincipal(), Permission.INFRASTRUCTURE_READ)
        );
        Page<Venue> page = venueRepository.findAll( spec, pageable );

        return new PageModel<>(
                page,
                venueMapper::toDetailsResponseList
        );
    }

    @Transactional
    @Override
    public VenueDetailsResponse create(VenueCreateRequest request) {
        accessGuard.requireOrganizationPermission(request.organizationId(), Permission.INFRASTRUCTURE_WRITE);

        City city = cityRepository.findByIdAndDeletedAtIsNull( request.cityId() )
                .orElseThrow( () -> new EntityNotFoundException( "City", request.cityId() ) );

        Venue entity = venueMapper.toEntity( request );
        entity.setCity( city );
        entity.setOrganizationId( request.organizationId() );

        Venue venue = venueRepository.save( entity );
        eventPublisher.publishVenueSynced(
                VenueSyncedEvent.of(
                        venue.getId(), venue.getCityId(), venue.getOrganizationId(), venue.getName()
                )
        );

        return venueMapper.toDetailsResponse( venue );
    }

    @Transactional
    @Override
    public VenueDetailsResponse update(Long id, VenueUpdateRequest request) {
        Venue venue = venueRepository.findById( id )
                .orElseThrow( () -> new EntityNotFoundException( "Venue", id ) );

        accessGuard.requireVenuePermission(
                venue.getOrganizationId(),
                venue.getId(),
                Permission.INFRASTRUCTURE_WRITE
        );

        String oldName = venue.getName();
        Long oldCityId = venue.getCityId();

        if (request.cityId() != null && !request.cityId().equals( oldCityId )) {
            City city;
            if (!venue.isDeleted()) {
                city = cityRepository.findByIdAndDeletedAtIsNull( request.cityId() )
                        .orElseThrow( () -> new EntityNotFoundException( "City", request.cityId() ) );
            } else {
                city = cityRepository.findById( request.cityId() )
                        .orElseThrow( () -> new EntityNotFoundException( "City", request.cityId() ) );
            }
            venue.setCity( city );
        }

        venueMapper.updateEntityFromDto( request, venue );

        if (venue.isDeleted()) {
            return venueMapper.toDetailsResponse( venue );
        }

        if (!Objects.equals(oldName, venue.getName())
                || !Objects.equals(oldCityId, venue.getCityId())) {
            eventPublisher.publishVenueSynced(
                    VenueSyncedEvent.of(
                            venue.getId(), venue.getCityId(), venue.getOrganizationId(), venue.getName()
                    )
            );
        }

        return venueMapper.toDetailsResponse( venue );
    }

    @Transactional
    @Override
    public void delete(Long id, boolean cascade) {
        Venue venue = venueRepository.findById( id )
                .orElseThrow( () -> new EntityNotFoundException( "Venue", id ) );

        accessGuard.requireOrganizationPermission(venue.getOrganizationId(), Permission.INFRASTRUCTURE_WRITE);

        if (venue.isDeleted()) {
            return;
        }

        if (!cascade && hallRepository.existsByVenueIdAndDeletedAtIsNull( id )) {
            throw new ConflictException("Venue " + id + " has active halls. Use cascade=true to delete.");
        }

        UUID operationId = venue.markDeleted();
        Instant now = Instant.now();

        List<Long> affectedHallIds = List.of();

        if (cascade) {
            affectedHallIds = hallRepository.findActiveIdsByVenueId( id );

            seatRepository.softDeleteActiveByVenueId( id, operationId, now );
            hallRepository.softDeleteActiveByVenueId( id, operationId, now );
        }

        eventPublisher.publishEntityDeleted(
                InfrastructureEntityDeletedEvent.of(
                        InfrastructureEntityType.VENUE, id, operationId
                )
        );
        for (Long hallId : affectedHallIds) {
            eventPublisher.publishEntityDeleted(
                    InfrastructureEntityDeletedEvent.of(
                            InfrastructureEntityType.HALL, hallId, operationId
                    )
            );
        }
    }

    @Transactional
    @Override
    public VenueDetailsResponse restore(Long id, boolean cascade) {
        Venue venue = venueRepository.findById(id)
                .orElseThrow( () -> new EntityNotFoundException( "Venue", id ) );

        accessGuard.requireOrganizationPermission(venue.getOrganizationId(), Permission.INFRASTRUCTURE_WRITE);

        if ( !venue.isDeleted() ) {
            throw new EntityNotDeletedException("Venue", id);
        } else if ( venue.getCity().isDeleted() ) {
            throw new ConflictException("Cannot restore Venue " + id +
                    " because its associated City " + venue.getCity().getId() + " has been deleted");
        }

        UUID operationId = venue.restore();
        Instant now = Instant.now();

        List<Long> restoredHallIds = List.of();

        if (cascade && operationId != null) {
            restoredHallIds = hallRepository.findIdsByVenueIdAndDeletionOperationId( id, operationId );

            hallRepository.restoreByOperationId( operationId, now );
            seatRepository.restoreByOperationId( operationId, now );
        }

        eventPublisher.publishEntityRestored(
                InfrastructureEntityRestoredEvent.of(
                        InfrastructureEntityType.VENUE, id, operationId
                )
        );
        for (Long hallId : restoredHallIds) {
            eventPublisher.publishEntityRestored(
                    InfrastructureEntityRestoredEvent.of(
                            InfrastructureEntityType.HALL, hallId, operationId
                    )
            );
        }

        return venueMapper.toDetailsResponse( venue );
    }
}
