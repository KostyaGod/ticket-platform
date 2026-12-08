package dev.kostya.ticketplatform.infrastucture.services;

import dev.kostya.ticketplatform.common.dto.base.EntityMetadata;
import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityDeletedEvent;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityRestoredEvent;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityType;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.exception.EntityNotDeletedException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.common.exception.ForbiddenException;
import dev.kostya.ticketplatform.common.security.AccessGuard;
import dev.kostya.ticketplatform.infrastructure.dto.request.SeatCreateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.request.SeatUpdateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.response.SeatDetailsResponse;
import dev.kostya.ticketplatform.infrastructure.entity.Hall;
import dev.kostya.ticketplatform.infrastructure.entity.Seat;
import dev.kostya.ticketplatform.infrastructure.entity.Venue;
import dev.kostya.ticketplatform.infrastructure.enums.SeatType;
import dev.kostya.ticketplatform.infrastructure.integration.events.InfrastructureEventPublisher;
import dev.kostya.ticketplatform.infrastructure.mapper.SeatMapper;
import dev.kostya.ticketplatform.infrastructure.repositories.HallRepository;
import dev.kostya.ticketplatform.infrastructure.repositories.SeatRepository;
import dev.kostya.ticketplatform.infrastructure.services.SeatServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SeatServiceImplTest {

    @Mock
    private HallRepository hallRepository;
    @Mock
    private SeatRepository seatRepository;
    @Mock
    private InfrastructureEventPublisher eventPublisher;
    @Mock
    private SeatMapper seatMapper;
    @Mock
    private AccessGuard accessGuard;

    @InjectMocks
    private SeatServiceImpl seatService;

    private Hall hall;
    private Seat seat;
    private SeatDetailsResponse response;

    @BeforeEach
    void setUp() {
        Venue venue = new Venue();
        venue.setId(10L);
        venue.setOrganizationId(50L);

        hall = new Hall();
        hall.setId(100L);
        hall.setName("Main Hall");
        hall.setVenue(venue);

        seat = new Seat();
        seat.setId(500L);
        seat.setHall(hall);
        seat.setRowNumber(3);
        seat.setSeatNumber(12);
        seat.setSeatType(SeatType.VIP);

        response = new SeatDetailsResponse(500L, 100L, 3, 12, SeatType.VIP, new EntityMetadata<>(seat));
    }

    @Test
    void create_success_attachesActiveHallAndSaves() {
        SeatCreateRequest request = new SeatCreateRequest(100L, 3, 12, SeatType.VIP);
        Seat newSeat = new Seat();

        when(hallRepository.findByIdAndDeletedAtIsNull(100L)).thenReturn(Optional.of(hall));
        when(seatMapper.toEntity(request)).thenReturn(newSeat);
        when(seatRepository.save(newSeat)).thenReturn(seat);
        when(seatMapper.toDetailsResponse(seat)).thenReturn(response);

        SeatDetailsResponse result = seatService.create(request);

        assertSame(response, result);
        assertSame(hall, newSeat.getHall());
    }

    @Test
    void create_hallNotFound_throwsEntityNotFoundException() {
        SeatCreateRequest request = new SeatCreateRequest(999L, 1, 1, SeatType.STANDARD);
        when(hallRepository.findByIdAndDeletedAtIsNull(999L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> seatService.create(request));
        verifyNoInteractions(seatRepository);
    }

    @Test
    void update_hallChangedForActiveSeat_usesActiveHallLookup() {
        Hall otherHall = new Hall();
        otherHall.setId(200L);
        otherHall.setVenue(hall.getVenue());
        SeatUpdateRequest request = new SeatUpdateRequest(200L, null, null, SeatType.COMFORT, null);

        when(seatRepository.findById(500L)).thenReturn(Optional.of(seat));
        when(hallRepository.findByIdAndDeletedAtIsNull(200L)).thenReturn(Optional.of(otherHall));
        when(seatMapper.toDetailsResponse(seat)).thenReturn(response);

        seatService.update(500L, request);

        assertEquals(200L, seat.getHallId());
        verify(seatMapper).updateEntityFromDto(request, seat);
    }

    @Test
    void delete_activeSeat_marksDeletedAndPublishesEvent() {
        when(seatRepository.findById(500L)).thenReturn(Optional.of(seat));

        seatService.delete(500L, false);

        assertTrue(seat.isDeleted());
        ArgumentCaptor<InfrastructureEntityDeletedEvent> captor =
                ArgumentCaptor.forClass(InfrastructureEntityDeletedEvent.class);
        verify(eventPublisher).publishEntityDeleted(captor.capture());
        assertEquals(InfrastructureEntityType.SEAT, captor.getValue().entityType());
        assertEquals(500L, captor.getValue().entityId());
        assertEquals(seat.getDeletionOperationId(), captor.getValue().deletionOperationId());
    }

    @Test
    void delete_alreadyDeleted_isIdempotent() {
        seat.markDeleted();
        when(seatRepository.findById(500L)).thenReturn(Optional.of(seat));

        seatService.delete(500L, false);

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void restore_parentHallDeleted_throwsConflictException() {
        seat.markDeleted();
        hall.markDeleted();
        when(seatRepository.findById(500L)).thenReturn(Optional.of(seat));

        assertThrows(ConflictException.class, () -> seatService.restore(500L, false));
        assertTrue(seat.isDeleted());
    }

    @Test
    void restore_notDeleted_throwsEntityNotDeletedException() {
        when(seatRepository.findById(500L)).thenReturn(Optional.of(seat));

        assertThrows(EntityNotDeletedException.class, () -> seatService.restore(500L, false));
    }

    @Test
    void restore_success_clearsDeletedAtAndPublishesEvent() {
        UUID opId = seat.markDeleted();
        when(seatRepository.findById(500L)).thenReturn(Optional.of(seat));
        when(seatMapper.toDetailsResponse(seat)).thenReturn(response);

        SeatDetailsResponse result = seatService.restore(500L, false);

        assertSame(response, result);
        assertFalse(seat.isDeleted());
        ArgumentCaptor<InfrastructureEntityRestoredEvent> captor =
                ArgumentCaptor.forClass(InfrastructureEntityRestoredEvent.class);
        verify(eventPublisher).publishEntityRestored(captor.capture());
        assertEquals(InfrastructureEntityType.SEAT, captor.getValue().entityType());
        assertEquals(500L, captor.getValue().entityId());
        assertEquals(opId, captor.getValue().deletionOperationId());
    }

    @Test
    void update_forbiddenForVenue_throwsForbiddenException() {
        SeatUpdateRequest request = new SeatUpdateRequest(null, null, null, SeatType.COMFORT, null);
        when(seatRepository.findById(500L)).thenReturn(Optional.of(seat));
        doThrow(new ForbiddenException("Missing permission"))
                .when(accessGuard).requireVenuePermission(50L, 10L, Permission.INFRASTRUCTURE_WRITE);

        assertThrows(ForbiddenException.class, () -> seatService.update(500L, request));
        verifyNoInteractions(seatMapper);
    }
}
