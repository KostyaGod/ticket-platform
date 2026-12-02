package dev.kostya.ticketplatform.infrastructure.services;

import dev.kostya.ticketplatform.common.dto.base.EntityReference;
import dev.kostya.ticketplatform.common.events.infrastructure.CitySyncedEvent;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityDeletedEvent;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityRestoredEvent;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityType;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.exception.EntityNotDeletedException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.common.dto.base.PageModel;
import dev.kostya.ticketplatform.infrastructure.dto.request.CityCreateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.request.CityFilter;
import dev.kostya.ticketplatform.infrastructure.dto.request.CityUpdateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.response.CityDetailsResponse;
import dev.kostya.ticketplatform.infrastructure.dto.response.CityWithChildrenResponse;
import dev.kostya.ticketplatform.infrastructure.entity.City;
import dev.kostya.ticketplatform.infrastructure.integration.events.InfrastructureEventPublisher;
import dev.kostya.ticketplatform.infrastructure.mapper.CityMapper;
import dev.kostya.ticketplatform.infrastructure.repositories.CityRepository;
import dev.kostya.ticketplatform.infrastructure.repositories.HallRepository;
import dev.kostya.ticketplatform.infrastructure.repositories.SeatRepository;
import dev.kostya.ticketplatform.infrastructure.repositories.VenueRepository;
import dev.kostya.ticketplatform.infrastructure.specifications.CitySpecification;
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
public class CityServiceImpl implements CityService {
    private final CityRepository cityRepository;
    private final VenueRepository venueRepository;
    private final HallRepository hallRepository;
    private final SeatRepository seatRepository;
    private final InfrastructureEventPublisher eventPublisher;
    private final CityMapper cityMapper;

    @Transactional(readOnly = true)
    @Override
    public PageModel<EntityReference<City>> getReferences(
            String nameFilter,
            Pageable pageable
    ) {
        Page<EntityReference<City>> page = cityRepository
                .findByNameContainingIgnoreCaseAndDeletedAtIsNull( nameFilter, pageable);

        return new PageModel<>( page );
    }

    @Transactional(readOnly = true)
    @Override
    public CityWithChildrenResponse getCity(Long cityId) {
        City city = cityRepository.findById( cityId )
                .orElseThrow( () -> new EntityNotFoundException( "City", cityId ) );

        return cityMapper.toWithChildrenResponse( city );
    }

    @Transactional(readOnly = true)
    @Override
    public PageModel<CityDetailsResponse> getCities(CityFilter filter, Pageable pageable) {
        Specification<City> spec = CitySpecification.filterByCityFilter( filter );
        Page<City> page = cityRepository.findAll( spec, pageable );

        return new PageModel<>(
                page,
                cityMapper::toDetailsResponseList
        );
    }

    @Transactional
    @Override
    public CityDetailsResponse create(CityCreateRequest request) {
        City city = cityRepository.save( cityMapper.toEntity( request ) );
        eventPublisher.publishCitySynced(
                CitySyncedEvent.of( city.getId(), city.getName() )
        );

        return cityMapper.toDetailsResponse( city );
    }

    @Transactional
    @Override
    public CityDetailsResponse update(Long id, CityUpdateRequest request) {
        City city = cityRepository.findById( id )
                .orElseThrow( () -> new EntityNotFoundException( "City", id ) );

        String oldName = city.getName();
        cityMapper.updateEntityFromDto( request, city );

        if (!city.isDeleted() && !Objects.equals(oldName, city.getName())) {
            eventPublisher.publishCitySynced(
                    CitySyncedEvent.of( city.getId(), city.getName() )
            );
        }

        return cityMapper.toDetailsResponse( city );
    }

    @Transactional
    @Override
    public void delete(Long id, boolean cascade) {
        City city = cityRepository.findById( id )
                .orElseThrow( () -> new EntityNotFoundException( "City", id ) );
        if (city.isDeleted()) {
            return;
        }

        if (!cascade && venueRepository.existsByCityIdAndDeletedAtIsNull( id )) {
            throw new ConflictException("City " + id + " has active venues. Use cascade=true to delete.");
        }

        UUID operationId = city.markDeleted();
        Instant now = Instant.now();

        List<Long> affectedVenueIds = List.of();
        List<Long> affectedHallIds = List.of();

        if (cascade) {
            affectedVenueIds = venueRepository.findActiveIdsByCityId(id);
            affectedHallIds = hallRepository.findActiveIdsByCityId(id);

            seatRepository.softDeleteActiveByCityId( id, operationId, now );
            hallRepository.softDeleteActiveByCityId( id, operationId, now );
            venueRepository.softDeleteActiveByCityId( id, operationId, now );
        }

        eventPublisher.publishEntityDeleted(
                InfrastructureEntityDeletedEvent.of(
                        InfrastructureEntityType.CITY, id, operationId
                )
        );

        for (Long venueId : affectedVenueIds) {
            eventPublisher.publishEntityDeleted(
                    InfrastructureEntityDeletedEvent.of(
                            InfrastructureEntityType.VENUE, venueId, operationId
                    )
            );
        }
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
    public CityDetailsResponse restore(Long id, boolean cascade) {
        City city = cityRepository.findById(id)
                .orElseThrow( () -> new EntityNotFoundException( "City", id ) );

        if ( !city.isDeleted() ) {
            throw new EntityNotDeletedException("City", id);
        }

        UUID operationId = city.restore();
        Instant now = Instant.now();

        List<Long> affectedVenueIds = List.of();
        List<Long> affectedHallIds = List.of();

        if (cascade && operationId != null) {
            affectedVenueIds = venueRepository.findIdsByCityIdAndDeletionOperationId( id, operationId);
            affectedHallIds = hallRepository.findIdsByCityIdAndDeletionOperationId( id, operationId );

            venueRepository.restoreByCityIdAndOperationId( id, operationId, now );
            hallRepository.restoreByOperationId( operationId, now );
            seatRepository.restoreByOperationId( operationId, now );
        }

        eventPublisher.publishEntityRestored(
                InfrastructureEntityRestoredEvent.of(
                        InfrastructureEntityType.CITY, id, operationId
                )
        );

        for (Long venueId : affectedVenueIds) {
            eventPublisher.publishEntityRestored(
                    InfrastructureEntityRestoredEvent.of(
                            InfrastructureEntityType.VENUE, venueId, operationId
                    )
            );
        }

        for (Long hallId : affectedHallIds) {
            eventPublisher.publishEntityRestored(
                    InfrastructureEntityRestoredEvent.of(
                            InfrastructureEntityType.HALL, hallId, operationId
                    )
            );
        }

        return cityMapper.toDetailsResponse( city );
    }
}
