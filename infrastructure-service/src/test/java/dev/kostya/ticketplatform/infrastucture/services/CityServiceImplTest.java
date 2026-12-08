package dev.kostya.ticketplatform.infrastucture.services;

import dev.kostya.ticketplatform.common.dto.base.EntityMetadata;
import dev.kostya.ticketplatform.common.events.infrastructure.CitySyncedEvent;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityDeletedEvent;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityRestoredEvent;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityType;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.exception.EntityNotDeletedException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.infrastructure.dto.request.CityCreateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.request.CityUpdateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.response.CityDetailsResponse;
import dev.kostya.ticketplatform.infrastructure.entity.City;
import dev.kostya.ticketplatform.infrastructure.integration.events.InfrastructureEventPublisher;
import dev.kostya.ticketplatform.infrastructure.mapper.CityMapper;
import dev.kostya.ticketplatform.infrastructure.repositories.CityRepository;
import dev.kostya.ticketplatform.infrastructure.repositories.HallRepository;
import dev.kostya.ticketplatform.infrastructure.repositories.SeatRepository;
import dev.kostya.ticketplatform.infrastructure.repositories.VenueRepository;
import dev.kostya.ticketplatform.infrastructure.services.CityServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CityServiceImplTest {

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
    private CityMapper cityMapper;

    @InjectMocks
    private CityServiceImpl cityService;

    private City city;
    private CityDetailsResponse detailsResponse;

    @BeforeEach
    void setUp() {
        city = new City();
        city.setId(1L);
        city.setName("Moscow");
        city.setTimezone("Europe/Moscow");

        detailsResponse = new CityDetailsResponse(1L, "Moscow", "Europe/Moscow", new EntityMetadata<>(city));
    }

    @Test
    void create_savesCityAndPublishesSyncedEvent() {
        CityCreateRequest request = new CityCreateRequest("Moscow", "Europe/Moscow");
        when(cityMapper.toEntity(request)).thenReturn(city);
        when(cityRepository.save(city)).thenReturn(city);
        when(cityMapper.toDetailsResponse(city)).thenReturn(detailsResponse);

        CityDetailsResponse result = cityService.create(request);

        assertSame(detailsResponse, result);
        ArgumentCaptor<CitySyncedEvent> captor = ArgumentCaptor.forClass(CitySyncedEvent.class);
        verify(eventPublisher).publishCitySynced(captor.capture());
        assertEquals(1L, captor.getValue().cityId());
        assertEquals("Moscow", captor.getValue().name());
    }

    @Test
    void update_nameChangedForActiveCity_publishesSyncedEvent() {
        CityUpdateRequest request = new CityUpdateRequest("Saint Petersburg", null, null);
        when(cityRepository.findById(1L)).thenReturn(Optional.of(city));
        doAnswer(inv -> {
            city.setName("Saint Petersburg");
            return null;
        }).when(cityMapper).updateEntityFromDto(request, city);
        when(cityMapper.toDetailsResponse(city)).thenReturn(detailsResponse);

        cityService.update(1L, request);

        ArgumentCaptor<CitySyncedEvent> captor = ArgumentCaptor.forClass(CitySyncedEvent.class);
        verify(eventPublisher).publishCitySynced(captor.capture());
        assertEquals("Saint Petersburg", captor.getValue().name());
    }

    @Test
    void update_nameUnchanged_doesNotPublishSyncedEvent() {
        CityUpdateRequest request = new CityUpdateRequest(null, "Europe/Samara", null);
        when(cityRepository.findById(1L)).thenReturn(Optional.of(city));
        when(cityMapper.toDetailsResponse(city)).thenReturn(detailsResponse);

        cityService.update(1L, request);

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void update_deletedCity_doesNotPublishSyncedEvent() {
        city.markDeleted();
        CityUpdateRequest request = new CityUpdateRequest("New Name", null, null);
        when(cityRepository.findById(1L)).thenReturn(Optional.of(city));
        doAnswer(inv -> {
            city.setName("New Name");
            return null;
        }).when(cityMapper).updateEntityFromDto(request, city);
        when(cityMapper.toDetailsResponse(city)).thenReturn(detailsResponse);

        cityService.update(1L, request);

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void delete_nonCascadeWithActiveVenues_throwsConflictException() {
        when(cityRepository.findById(1L)).thenReturn(Optional.of(city));
        when(venueRepository.existsByCityIdAndDeletedAtIsNull(1L)).thenReturn(true);

        assertThrows(ConflictException.class, () -> cityService.delete(1L, false));
        assertFalse(city.isDeleted());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void delete_cascadeTrue_softDeletesHierarchyAndPublishesAllDeletedEvents() {
        when(cityRepository.findById(1L)).thenReturn(Optional.of(city));
        when(venueRepository.findActiveIdsByCityId(1L)).thenReturn(List.of(10L, 11L));
        when(hallRepository.findActiveIdsByCityId(1L)).thenReturn(List.of(100L));

        cityService.delete(1L, true);

        assertTrue(city.isDeleted());
        UUID opId = city.getDeletionOperationId();
        assertNotNull(opId);

        verify(seatRepository).softDeleteActiveByCityId(eq(1L), eq(opId), any(Instant.class));
        verify(hallRepository).softDeleteActiveByCityId(eq(1L), eq(opId), any(Instant.class));
        verify(venueRepository).softDeleteActiveByCityId(eq(1L), eq(opId), any(Instant.class));

        ArgumentCaptor<InfrastructureEntityDeletedEvent> captor =
                ArgumentCaptor.forClass(InfrastructureEntityDeletedEvent.class);
        verify(eventPublisher, times(4)).publishEntityDeleted(captor.capture());

        List<InfrastructureEntityDeletedEvent> events = captor.getAllValues();
        assertEquals(InfrastructureEntityType.CITY, events.get(0).entityType());
        assertEquals(1L, events.get(0).entityId());
        assertEquals(InfrastructureEntityType.VENUE, events.get(1).entityType());
        assertEquals(10L, events.get(1).entityId());
        assertEquals(InfrastructureEntityType.VENUE, events.get(2).entityType());
        assertEquals(11L, events.get(2).entityId());
        assertEquals(InfrastructureEntityType.HALL, events.get(3).entityType());
        assertEquals(100L, events.get(3).entityId());
    }

    @Test
    void delete_alreadyDeleted_isIdempotent() {
        city.markDeleted();
        when(cityRepository.findById(1L)).thenReturn(Optional.of(city));

        cityService.delete(1L, true);

        verifyNoInteractions(venueRepository, hallRepository, seatRepository, eventPublisher);
    }

    @Test
    void restore_cascadeTrue_restoresHierarchyAndPublishesRestoredEvents() {
        UUID opId = city.markDeleted();
        when(cityRepository.findById(1L)).thenReturn(Optional.of(city));
        when(venueRepository.findIdsByCityIdAndDeletionOperationId(1L, opId)).thenReturn(List.of(10L));
        when(hallRepository.findIdsByCityIdAndDeletionOperationId(1L, opId)).thenReturn(List.of(100L, 101L));
        when(cityMapper.toDetailsResponse(city)).thenReturn(detailsResponse);

        CityDetailsResponse result = cityService.restore(1L, true);

        assertSame(detailsResponse, result);
        assertFalse(city.isDeleted());
        verify(venueRepository).restoreByCityIdAndOperationId(eq(1L), eq(opId), any(Instant.class));
        verify(hallRepository).restoreByOperationId(eq(opId), any(Instant.class));
        verify(seatRepository).restoreByOperationId(eq(opId), any(Instant.class));

        ArgumentCaptor<InfrastructureEntityRestoredEvent> captor =
                ArgumentCaptor.forClass(InfrastructureEntityRestoredEvent.class);
        verify(eventPublisher, times(4)).publishEntityRestored(captor.capture());
        assertEquals(InfrastructureEntityType.CITY, captor.getAllValues().get(0).entityType());
        assertEquals(InfrastructureEntityType.VENUE, captor.getAllValues().get(1).entityType());
        assertEquals(InfrastructureEntityType.HALL, captor.getAllValues().get(2).entityType());
        assertEquals(InfrastructureEntityType.HALL, captor.getAllValues().get(3).entityType());
    }

    @Test
    void restore_notDeleted_throwsEntityNotDeletedException() {
        when(cityRepository.findById(1L)).thenReturn(Optional.of(city));

        assertThrows(EntityNotDeletedException.class, () -> cityService.restore(1L, false));
    }

    @Test
    void getCity_notFound_throwsEntityNotFoundException() {
        when(cityRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> cityService.getCity(99L));
    }
}
