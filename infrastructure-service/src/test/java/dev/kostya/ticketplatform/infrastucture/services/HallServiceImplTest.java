package dev.kostya.ticketplatform.infrastucture.services;

import dev.kostya.ticketplatform.common.dto.base.EntityMetadata;
import dev.kostya.ticketplatform.common.dto.base.EntityReference;
import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.events.infrastructure.HallSyncedEvent;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityDeletedEvent;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityRestoredEvent;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityType;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.exception.EntityNotDeletedException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.common.exception.ForbiddenException;
import dev.kostya.ticketplatform.common.security.AccessGuard;
import dev.kostya.ticketplatform.infrastructure.dto.request.HallCreateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.request.HallUpdateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.response.HallDetailsResponse;
import dev.kostya.ticketplatform.infrastructure.entity.Hall;
import dev.kostya.ticketplatform.infrastructure.entity.Venue;
import dev.kostya.ticketplatform.infrastructure.integration.events.InfrastructureEventPublisher;
import dev.kostya.ticketplatform.infrastructure.mapper.HallMapper;
import dev.kostya.ticketplatform.infrastructure.repositories.HallRepository;
import dev.kostya.ticketplatform.infrastructure.repositories.SeatRepository;
import dev.kostya.ticketplatform.infrastructure.repositories.VenueRepository;
import dev.kostya.ticketplatform.infrastructure.services.HallServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class HallServiceImplTest {

    @Mock
    private VenueRepository venueRepository;
    @Mock
    private HallRepository hallRepository;
    @Mock
    private SeatRepository seatRepository;
    @Mock
    private InfrastructureEventPublisher eventPublisher;
    @Mock
    private HallMapper hallMapper;
    @Mock
    private AccessGuard accessGuard;

    @InjectMocks
    private HallServiceImpl hallService;

    private Venue venue;
    private Hall hall;
    private HallDetailsResponse response;

    @BeforeEach
    void setUp() {
        venue = new Venue();
        venue.setId(10L);
        venue.setName("Main Arena");
        venue.setOrganizationId(50L);

        hall = new Hall();
        hall.setId(100L);
        hall.setName("Red Hall");
        hall.setVenue(venue);

        response = new HallDetailsResponse(
                100L, "Red Hall", new EntityReference<>(10L, "Main Arena"), new EntityMetadata<>(hall)
        );
    }

    @Test
    void create_success_publishesHallSyncedEvent() {
        HallCreateRequest request = new HallCreateRequest("Red Hall", 10L, null);
        Hall newHall = new Hall();
        newHall.setId(100L);
        newHall.setName("Red Hall");

        when(venueRepository.findByIdAndDeletedAtIsNull(10L)).thenReturn(Optional.of(venue));
        when(hallMapper.toEntity(request)).thenReturn(newHall);
        when(hallRepository.save(newHall)).thenReturn(newHall);
        when(hallMapper.toDetailsResponse(newHall)).thenReturn(response);

        HallDetailsResponse result = hallService.create(request);

        assertSame(response, result);
        assertSame(venue, newHall.getVenue());

        ArgumentCaptor<HallSyncedEvent> captor = ArgumentCaptor.forClass(HallSyncedEvent.class);
        verify(eventPublisher).publishHallSynced(captor.capture());
        assertEquals(100L, captor.getValue().hallId());
        assertEquals(10L, captor.getValue().venueId());
        assertEquals("Red Hall", captor.getValue().name());
    }

    @Test
    void create_venueNotFound_throwsEntityNotFoundException() {
        HallCreateRequest request = new HallCreateRequest("Red Hall", 99L, null);
        when(venueRepository.findByIdAndDeletedAtIsNull(99L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> hallService.create(request));
        verifyNoInteractions(hallRepository, eventPublisher);
    }

    @Test
    void update_nameOrVenueChanged_publishesHallSyncedEvent() {
        Venue newVenue = new Venue();
        newVenue.setId(20L);
        newVenue.setOrganizationId(50L);

        HallUpdateRequest request = new HallUpdateRequest("Blue Hall", 20L, null, null);
        when(hallRepository.findById(100L)).thenReturn(Optional.of(hall));
        when(venueRepository.findByIdAndDeletedAtIsNull(20L)).thenReturn(Optional.of(newVenue));
        doAnswer(inv -> {
            hall.setName("Blue Hall");
            return null;
        }).when(hallMapper).updateEntityFromDto(request, hall);
        when(hallMapper.toDetailsResponse(hall)).thenReturn(response);

        hallService.update(100L, request);

        ArgumentCaptor<HallSyncedEvent> captor = ArgumentCaptor.forClass(HallSyncedEvent.class);
        verify(eventPublisher).publishHallSynced(captor.capture());
        verify(accessGuard).requireVenuePermission(50L, 10L, Permission.INFRASTRUCTURE_WRITE);
        verify(accessGuard).requireVenuePermission(50L, 20L, Permission.INFRASTRUCTURE_WRITE);
        assertEquals(20L, captor.getValue().venueId());
        assertEquals("Blue Hall", captor.getValue().name());
    }

    @Test
    void delete_nonCascadeWithActiveSeats_throwsConflictException() {
        when(hallRepository.findById(100L)).thenReturn(Optional.of(hall));
        when(seatRepository.existsByHallIdAndDeletedAtIsNull(100L)).thenReturn(true);

        assertThrows(ConflictException.class, () -> hallService.delete(100L, false));
        assertFalse(hall.isDeleted());
    }

    @Test
    void delete_cascadeTrue_softDeletesSeatsAndPublishesEvent() {
        when(hallRepository.findById(100L)).thenReturn(Optional.of(hall));

        hallService.delete(100L, true);

        assertTrue(hall.isDeleted());
        UUID opId = hall.getDeletionOperationId();
        verify(seatRepository).softDeleteActiveByHallId(eq(100L), eq(opId), any(Instant.class));

        ArgumentCaptor<InfrastructureEntityDeletedEvent> captor =
                ArgumentCaptor.forClass(InfrastructureEntityDeletedEvent.class);
        verify(eventPublisher).publishEntityDeleted(captor.capture());
        assertEquals(InfrastructureEntityType.HALL, captor.getValue().entityType());
        assertEquals(100L, captor.getValue().entityId());
    }

    @Test
    void restore_parentVenueDeleted_throwsConflictException() {
        hall.markDeleted();
        venue.markDeleted();
        when(hallRepository.findById(100L)).thenReturn(Optional.of(hall));

        assertThrows(ConflictException.class, () -> hallService.restore(100L, true));
        assertTrue(hall.isDeleted());
    }

    @Test
    void restore_notDeleted_throwsEntityNotDeletedException() {
        when(hallRepository.findById(100L)).thenReturn(Optional.of(hall));

        assertThrows(EntityNotDeletedException.class, () -> hallService.restore(100L, true));
    }

    @Test
    void restore_cascadeTrue_restoresSeatsAndPublishesEvent() {
        UUID opId = hall.markDeleted();
        when(hallRepository.findById(100L)).thenReturn(Optional.of(hall));
        when(hallMapper.toDetailsResponse(hall)).thenReturn(response);

        HallDetailsResponse result = hallService.restore(100L, true);

        assertSame(response, result);
        assertFalse(hall.isDeleted());
        verify(seatRepository).restoreByOperationId(eq(opId), any(Instant.class));

        ArgumentCaptor<InfrastructureEntityRestoredEvent> captor =
                ArgumentCaptor.forClass(InfrastructureEntityRestoredEvent.class);
        verify(eventPublisher).publishEntityRestored(captor.capture());
        assertEquals(InfrastructureEntityType.HALL, captor.getValue().entityType());
        assertEquals(100L, captor.getValue().entityId());
        assertEquals(opId, captor.getValue().deletionOperationId());
    }

    @Test
    void create_forbiddenForVenue_throwsForbiddenException() {
        HallCreateRequest request = new HallCreateRequest("Red Hall", 10L, null);
        when(venueRepository.findByIdAndDeletedAtIsNull(10L)).thenReturn(Optional.of(venue));
        doThrow(new ForbiddenException("Missing permission"))
                .when(accessGuard).requireVenuePermission(50L, 10L, Permission.INFRASTRUCTURE_WRITE);

        assertThrows(ForbiddenException.class, () -> hallService.create(request));
        verifyNoInteractions(hallRepository, eventPublisher);
    }
}
