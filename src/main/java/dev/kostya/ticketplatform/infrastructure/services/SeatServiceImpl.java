package dev.kostya.ticketplatform.infrastructure.services;

import dev.kostya.ticketplatform.common.dto.base.EntityReference;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityDeletedEvent;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityRestoredEvent;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityType;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.infrastructure.dto.request.SeatCreateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.request.SeatFilter;
import dev.kostya.ticketplatform.infrastructure.dto.request.SeatUpdateRequest;
import dev.kostya.ticketplatform.common.dto.base.PageModel;
import dev.kostya.ticketplatform.infrastructure.dto.response.SeatDetailsResponse;
import dev.kostya.ticketplatform.infrastructure.entity.Hall;
import dev.kostya.ticketplatform.infrastructure.entity.Seat;
import dev.kostya.ticketplatform.common.exception.EntityNotDeletedException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.infrastructure.integration.events.InfrastructureEventPublisher;
import dev.kostya.ticketplatform.infrastructure.mapper.SeatMapper;
import dev.kostya.ticketplatform.infrastructure.repositories.HallRepository;
import dev.kostya.ticketplatform.infrastructure.repositories.SeatRepository;
import dev.kostya.ticketplatform.infrastructure.specifications.SeatSpecification;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SeatServiceImpl implements SeatService {
    private final HallRepository hallRepository;
    private final SeatRepository seatRepository;

    private final InfrastructureEventPublisher eventPublisher;
    private final SeatMapper seatMapper;

    @Transactional(readOnly = true)
    @Override
    public PageModel<EntityReference<Seat>> getReferences(
            Integer rowNumber,
            Integer seatNumber,
            Pageable pageable
    ) {
        Specification<Seat> spec = SeatSpecification.filterByRowNumberAndSeatNumber(
                rowNumber,
                seatNumber
        );

        Page<Seat> page = seatRepository.findAll( spec, pageable );

        return new PageModel<>(
                page.map(seatMapper::toReference)
        );
    }

    @Transactional(readOnly = true)
    @Override
    public SeatDetailsResponse getSeat(Long seatId) {
        Seat seat = seatRepository.findById( seatId )
                .orElseThrow( () -> new EntityNotFoundException( "Seat", seatId ) );

        return seatMapper.toDetailsResponse( seat );
    }

    @Transactional(readOnly = true)
    @Override
    public PageModel<SeatDetailsResponse> getSeats(
            SeatFilter filter,
            Pageable pageable
    ) {
        Specification<Seat> spec = SeatSpecification.filterBySeatFilter( filter );

        Page<Seat> page = seatRepository.findAll( spec, pageable );

        return new PageModel<>(
                page.map( seatMapper::toDetailsResponse )
        );
    }

    @Transactional
    @Override
    public SeatDetailsResponse create(SeatCreateRequest request) {
        Hall hall = hallRepository.findByIdAndDeletedAtIsNull( request.hallId() )
                .orElseThrow( () -> new EntityNotFoundException( "Hall", request.hallId() ) );

        Seat entity = seatMapper.toEntity( request );
        entity.setHall( hall );

        Seat seat = seatRepository.save( entity );
        return seatMapper.toDetailsResponse( seat );
    }

    @Transactional
    @Override
    public SeatDetailsResponse update(Long id, SeatUpdateRequest request) {
        Seat seat = seatRepository.findById( id )
                .orElseThrow( () -> new EntityNotFoundException( "Seat", id ) );

        if (request.hallId() != null && !request.hallId().equals( seat.getHallId() )) {
            Hall hall;
            if (!seat.isDeleted()) {
                hall = hallRepository.findByIdAndDeletedAtIsNull( request.hallId() )
                        .orElseThrow( () -> new EntityNotFoundException( "Hall", request.hallId() ) );
            } else {
                hall = hallRepository.findById( request.hallId() )
                        .orElseThrow( () -> new EntityNotFoundException( "Hall", request.hallId() ) );
            }
            seat.setHall( hall );
        }

        seatMapper.updateEntityFromDto( request, seat );

        return seatMapper.toDetailsResponse( seat );
    }

    @Transactional
    @Override
    public void delete(Long id, boolean cascade) {
        Seat seat = seatRepository.findById( id )
                .orElseThrow( () -> new EntityNotFoundException( "Seat", id ) );

        if (seat.isDeleted()) {
            return;
        }

        UUID operationId = seat.markDeleted();

        eventPublisher.publishEntityDeleted(
                InfrastructureEntityDeletedEvent.of(
                        InfrastructureEntityType.SEAT, id, operationId
                )
        );
    }

    @Transactional
    @Override
    public SeatDetailsResponse restore(Long id, boolean cascade) {
        Seat seat = seatRepository.findById( id )
                .orElseThrow( () -> new EntityNotFoundException( "Seat", id ) );

        if ( !seat.isDeleted() ) {
            throw new EntityNotDeletedException("Seat", id);
        } else if ( seat.getHall().isDeleted() ) {
            throw new ConflictException("Cannot restore Seat " + id +
                    " because its associated Hall " + seat.getHall().getId() + " has been deleted");
        }

        UUID operationId = seat.restore();

        eventPublisher.publishEntityRestored(
                InfrastructureEntityRestoredEvent.of(
                        InfrastructureEntityType.SEAT, id, operationId
                )
        );

        return seatMapper.toDetailsResponse( seat );
    }
}
