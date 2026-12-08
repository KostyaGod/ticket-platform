package dev.kostya.ticketplatform.infrastucture.services;

import dev.kostya.ticketplatform.common.dto.base.EntityMetadata;
import dev.kostya.ticketplatform.common.dto.base.EntityReference;
import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityDeletedEvent;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityRestoredEvent;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityType;
import dev.kostya.ticketplatform.common.events.infrastructure.VenueSyncedEvent;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.exception.EntityNotDeletedException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.common.exception.ForbiddenException;
import dev.kostya.ticketplatform.common.security.AccessGuard;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.infrastructure.dto.request.VenueCreateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.request.VenueUpdateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.response.VenueDetailsResponse;
import dev.kostya.ticketplatform.infrastructure.entity.City;
import dev.kostya.ticketplatform.infrastructure.entity.Venue;
import dev.kostya.ticketplatform.infrastructure.integration.events.InfrastructureEventPublisher;
import dev.kostya.ticketplatform.infrastructure.mapper.VenueMapper;
import dev.kostya.ticketplatform.infrastructure.repositories.CityRepository;
import dev.kostya.ticketplatform.infrastructure.repositories.HallRepository;
import dev.kostya.ticketplatform.infrastructure.repositories.SeatRepository;
import dev.kostya.ticketplatform.infrastructure.repositories.VenueRepository;
import dev.kostya.ticketplatform.infrastructure.services.VenueServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VenueServiceImplTest {

    @Mock
    private CityRepository cityRepository;
    @Mock
    private VenueRepository venueRepository;
    @Mock
    private HallRepository hallRepository;
    @Mock
    private SeatRepository seatRepository;
    @Mock
    private InfrastructureEventPublisher eventPublisher;
    @Mock
    private VenueMapper venueMapper;
    @Mock
    private AccessGuard accessGuard;

    @InjectMocks
    private VenueServiceImpl venueService;

    private City city;
    private Venue venue;
    private VenueDetailsResponse response;

    @BeforeEach
    void setUp() {
        city = new City();
        city.setId(1L);
        city.setName("Moscow");

        venue = new Venue();
        venue.setId(10L);
        venue.setName("Luzhniki");
        venue.setCity(city);
        venue.setOrganizationId(50L);

        response = new VenueDetailsResponse(
                10L, "Luzhniki", new EntityReference<>(1L, "Moscow"), new EntityMetadata<>(venue)
        );
    }

    @Test
    void create_success_setsCityAndOrganizationAndPublishesEvent() {
        VenueCreateRequest request = new VenueCreateRequest("Luzhniki", 1L, 50L);
        Venue newVenue = new Venue();
        newVenue.setId(10L);
        newVenue.setName("Luzhniki");

        when(cityRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(city));
        when(venueMapper.toEntity(request)).thenReturn(newVenue);
        when(venueRepository.save(newVenue)).thenReturn(newVenue);
        when(venueMapper.toDetailsResponse(newVenue)).thenReturn(response);

        VenueDetailsResponse result = venueService.create(request);

        assertSame(response, result);
        assertSame(city, newVenue.getCity());
        assertEquals(50L, newVenue.getOrganizationId());

        ArgumentCaptor<VenueSyncedEvent> captor = ArgumentCaptor.forClass(VenueSyncedEvent.class);
        verify(eventPublisher).publishVenueSynced(captor.capture());
        assertEquals(10L, captor.getValue().venueId());
        assertEquals(1L, captor.getValue().cityId());
        assertEquals(50L, captor.getValue().organizationId());
    }

    @Test
    void create_cityNotFound_throwsEntityNotFoundException() {
        VenueCreateRequest request = new VenueCreateRequest("Luzhniki", 99L, 50L);
        when(cityRepository.findByIdAndDeletedAtIsNull(99L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> venueService.create(request));
        verifyNoInteractions(venueRepository, eventPublisher);
    }

    @Test
    void update_cityChangedForActiveVenue_usesActiveCityLookupAndPublishesEvent() {
        City newCity = new City();
        newCity.setId(2L);
        newCity.setName("Kazan");

        VenueUpdateRequest request = new VenueUpdateRequest(null, 2L, null);
        when(venueRepository.findById(10L)).thenReturn(Optional.of(venue));
        when(cityRepository.findByIdAndDeletedAtIsNull(2L)).thenReturn(Optional.of(newCity));
        when(venueMapper.toDetailsResponse(venue)).thenReturn(response);

        venueService.update(10L, request);

        assertEquals(2L, venue.getCityId());
        ArgumentCaptor<VenueSyncedEvent> captor = ArgumentCaptor.forClass(VenueSyncedEvent.class);
        verify(eventPublisher).publishVenueSynced(captor.capture());
        assertEquals(2L, captor.getValue().cityId());
    }

    @Test
    void update_deletedVenue_doesNotPublishEvent() {
        venue.markDeleted();
        VenueUpdateRequest request = new VenueUpdateRequest("Renamed", null, null);
        when(venueRepository.findById(10L)).thenReturn(Optional.of(venue));
        doAnswer(inv -> {
            venue.setName("Renamed");
            return null;
        }).when(venueMapper).updateEntityFromDto(request, venue);
        when(venueMapper.toDetailsResponse(venue)).thenReturn(response);

        venueService.update(10L, request);

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void delete_nonCascadeWithActiveHalls_throwsConflictException() {
        when(venueRepository.findById(10L)).thenReturn(Optional.of(venue));
        when(hallRepository.existsByVenueIdAndDeletedAtIsNull(10L)).thenReturn(true);

        assertThrows(ConflictException.class, () -> venueService.delete(10L, false));
        assertFalse(venue.isDeleted());
    }

    @Test
    void delete_cascadeTrue_softDeletesHallsAndSeatsAndPublishesEvents() {
        when(venueRepository.findById(10L)).thenReturn(Optional.of(venue));
        when(hallRepository.findActiveIdsByVenueId(10L)).thenReturn(List.of(100L, 101L));

        venueService.delete(10L, true);

        assertTrue(venue.isDeleted());
        UUID opId = venue.getDeletionOperationId();
        verify(seatRepository).softDeleteActiveByVenueId(eq(10L), eq(opId), any(Instant.class));
        verify(hallRepository).softDeleteActiveByVenueId(eq(10L), eq(opId), any(Instant.class));

        ArgumentCaptor<InfrastructureEntityDeletedEvent> captor =
                ArgumentCaptor.forClass(InfrastructureEntityDeletedEvent.class);
        verify(eventPublisher, times(3)).publishEntityDeleted(captor.capture());
        assertEquals(InfrastructureEntityType.VENUE, captor.getAllValues().get(0).entityType());
        assertEquals(InfrastructureEntityType.HALL, captor.getAllValues().get(1).entityType());
        assertEquals(InfrastructureEntityType.HALL, captor.getAllValues().get(2).entityType());
    }

    @Test
    void restore_parentCityDeleted_throwsConflictException() {
        venue.markDeleted();
        city.markDeleted();
        when(venueRepository.findById(10L)).thenReturn(Optional.of(venue));

        assertThrows(ConflictException.class, () -> venueService.restore(10L, true));
        assertTrue(venue.isDeleted());
    }

    @Test
    void restore_notDeleted_throwsEntityNotDeletedException() {
        when(venueRepository.findById(10L)).thenReturn(Optional.of(venue));

        assertThrows(EntityNotDeletedException.class, () -> venueService.restore(10L, false));
    }

    @Test
    void restore_cascadeTrue_restoresHallsAndSeatsAndPublishesEvents() {
        UUID opId = venue.markDeleted();
        when(venueRepository.findById(10L)).thenReturn(Optional.of(venue));
        when(hallRepository.findIdsByVenueIdAndDeletionOperationId(10L, opId)).thenReturn(List.of(100L));
        when(venueMapper.toDetailsResponse(venue)).thenReturn(response);

        VenueDetailsResponse result = venueService.restore(10L, true);

        assertSame(response, result);
        assertFalse(venue.isDeleted());
        verify(hallRepository).restoreByOperationId(eq(opId), any(Instant.class));
        verify(seatRepository).restoreByOperationId(eq(opId), any(Instant.class));

        ArgumentCaptor<InfrastructureEntityRestoredEvent> captor =
                ArgumentCaptor.forClass(InfrastructureEntityRestoredEvent.class);
        verify(eventPublisher, times(2)).publishEntityRestored(captor.capture());
        assertEquals(InfrastructureEntityType.VENUE, captor.getAllValues().get(0).entityType());
        assertEquals(InfrastructureEntityType.HALL, captor.getAllValues().get(1).entityType());
    }

    @Test
    void create_checksOrganizationPermissionAndThrowsWhenForbidden() {
        VenueCreateRequest request = new VenueCreateRequest("Luzhniki", 1L, 50L);
        doThrow(new ForbiddenException("Missing permission"))
                .when(accessGuard).requireOrganizationPermission(50L, Permission.INFRASTRUCTURE_WRITE);

        assertThrows(ForbiddenException.class, () -> venueService.create(request));
        verifyNoInteractions(cityRepository, venueRepository, eventPublisher);
    }

    @Test
    void update_checksVenuePermission() {
        VenueUpdateRequest request = new VenueUpdateRequest("Renamed", null, null);
        when(venueRepository.findById(10L)).thenReturn(Optional.of(venue));
        when(venueMapper.toDetailsResponse(venue)).thenReturn(response);

        venueService.update(10L, request);

        verify(accessGuard).requireVenuePermission(50L, 10L, Permission.INFRASTRUCTURE_WRITE);
    }

    @Test
    void delete_checksOrganizationPermission() {
        when(venueRepository.findById(10L)).thenReturn(Optional.of(venue));
        doThrow(new ForbiddenException("Missing permission"))
                .when(accessGuard).requireOrganizationPermission(50L, Permission.INFRASTRUCTURE_WRITE);

        assertThrows(ForbiddenException.class, () -> venueService.delete(10L, false));
        assertFalse(venue.isDeleted());
    }

    @Test
    @SuppressWarnings("unchecked")
    void getVenues_appliesAccessSpecification() {
        when(accessGuard.currentPrincipal()).thenReturn(new UserPrincipal(1L, Role.ROLE_ADMIN));
        Pageable pageable = PageRequest.of(0, 20);
        when(venueRepository.findAll(any(Specification.class), eq(pageable))).thenReturn(Page.empty(pageable));

        venueService.getVenues(null, pageable);

        verify(venueRepository).findAll(any(Specification.class), eq(pageable));
    }
}
