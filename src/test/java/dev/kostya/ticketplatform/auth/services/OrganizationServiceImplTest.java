package dev.kostya.ticketplatform.auth.services;

import dev.kostya.ticketplatform.auth.dto.request.OrganizationCreateRequest;
import dev.kostya.ticketplatform.auth.dto.request.OrganizationUpdateRequest;
import dev.kostya.ticketplatform.auth.dto.response.OrganizationResponse;
import dev.kostya.ticketplatform.auth.entity.Organization;
import dev.kostya.ticketplatform.auth.events.OrganizationUsersAccessChangedEvent;
import dev.kostya.ticketplatform.auth.integration.VenueOwnershipProvider;
import dev.kostya.ticketplatform.auth.repositories.OrganizationRepository;
import dev.kostya.ticketplatform.auth.repositories.ScopeRepository;
import dev.kostya.ticketplatform.common.dto.base.PageModel;
import dev.kostya.ticketplatform.common.enums.EntityStatus;
import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.exception.EntityNotDeletedException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.common.security.AccessGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrganizationServiceImplTest {

    @Mock
    private OrganizationRepository organizationRepository;
    @Mock
    private ScopeRepository scopeRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private AccessGuard accessGuard;
    @Mock
    private VenueOwnershipProvider venueOwnershipProvider;

    @InjectMocks
    private OrganizationServiceImpl service;

    private Organization org;

    @BeforeEach
    void setUp() {
        org = new Organization();
        org.setId(5L);
        org.setName("Live Arena Corp");
        org.setDescription("Main operator");
        org.setStatus(EntityStatus.ACTIVE);
    }

    @Test
    void getAll_returnsPageModel() {
        PageRequest pageable = PageRequest.of(0, 20);
        when(organizationRepository.findAllByDeletedAtIsNull(pageable))
                .thenReturn(new PageImpl<>(List.of(org), pageable, 1));

        PageModel<OrganizationResponse> result = service.getAll(pageable);

        assertEquals(1, result.model().size());
        assertEquals("Live Arena Corp", result.model().getFirst().name());
    }

    @Test
    void getById_checksPermissionAndReturnsOrganization() {
        when(organizationRepository.findByIdAndDeletedAtIsNull(5L)).thenReturn(Optional.of(org));

        OrganizationResponse response = service.getById(5L);

        verify(accessGuard).requireOrganizationPermission(5L, Permission.ORGANIZATION_READ);
        assertEquals(5L, response.id());
        assertEquals("Live Arena Corp", response.name());
    }

    @Test
    void getById_notFound_throwsEntityNotFoundException() {
        when(organizationRepository.findByIdAndDeletedAtIsNull(5L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> service.getById(5L));
        verify(accessGuard).requireOrganizationPermission(5L, Permission.ORGANIZATION_READ);
    }

    @Test
    void create_success() {
        OrganizationCreateRequest request = new OrganizationCreateRequest("  New Org  ", "  Desc  ");
        when(organizationRepository.existsByNameIgnoreCaseAndDeletedAtIsNull("New Org")).thenReturn(false);
        when(organizationRepository.save(any(Organization.class))).thenAnswer(inv -> {
            Organization saved = inv.getArgument(0);
            saved.setId(99L);
            return saved;
        });

        OrganizationResponse response = service.create(request);

        assertEquals(99L, response.id());
        assertEquals("New Org", response.name());
        assertEquals("Desc", response.description());
    }

    @Test
    void create_duplicateName_throwsConflictException() {
        OrganizationCreateRequest request = new OrganizationCreateRequest("Live Arena Corp", "Desc");
        when(organizationRepository.existsByNameIgnoreCaseAndDeletedAtIsNull("Live Arena Corp")).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.create(request));
        verify(organizationRepository, never()).save(any());
    }

    @Test
    void update_statusChanged_publishesAccessChangedEventForAffectedUsers() {
        OrganizationUpdateRequest request = new OrganizationUpdateRequest("Updated Name", "Updated Desc", EntityStatus.BLOCKED);
        when(organizationRepository.findById(5L)).thenReturn(Optional.of(org));
        when(organizationRepository.existsByNameIgnoreCaseAndDeletedAtIsNullAndIdNot("Updated Name", 5L)).thenReturn(false);
        when(scopeRepository.findDistinctActiveUserIdsByOrganizationId(5L)).thenReturn(List.of(1L, 2L));

        OrganizationResponse response = service.update(5L, request);

        assertEquals("Updated Name", response.name());
        assertEquals(EntityStatus.BLOCKED, org.getStatus());
        verify(eventPublisher).publishEvent(new OrganizationUsersAccessChangedEvent(List.of(1L, 2L)));
    }

    @Test
    void update_statusChangedWithNoAffectedUsers_doesNotPublishEvent() {
        OrganizationUpdateRequest request = new OrganizationUpdateRequest(null, null, EntityStatus.BLOCKED);
        when(organizationRepository.findById(5L)).thenReturn(Optional.of(org));
        when(scopeRepository.findDistinctActiveUserIdsByOrganizationId(5L)).thenReturn(List.of());

        service.update(5L, request);

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void update_duplicateNameForActiveOrg_throwsConflictException() {
        OrganizationUpdateRequest request = new OrganizationUpdateRequest("Other Org", null, null);
        when(organizationRepository.findById(5L)).thenReturn(Optional.of(org));
        when(organizationRepository.existsByNameIgnoreCaseAndDeletedAtIsNullAndIdNot("Other Org", 5L)).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.update(5L, request));
    }

    @Test
    void delete_hasActiveVenues_throwsConflictException() {
        when(organizationRepository.findById(5L)).thenReturn(Optional.of(org));
        when(venueOwnershipProvider.hasActiveVenues(5L)).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.delete(5L, true));
        assertFalse(org.isDeleted());
    }

    @Test
    void delete_nonCascadeWithActiveScopes_throwsConflictException() {
        when(organizationRepository.findById(5L)).thenReturn(Optional.of(org));
        when(venueOwnershipProvider.hasActiveVenues(5L)).thenReturn(false);
        when(scopeRepository.existsByOrganizationIdAndDeletedAtIsNull(5L)).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.delete(5L, false));
        assertFalse(org.isDeleted());
    }

    @Test
    void delete_cascadeTrue_softDeletesOrgAndScopesAndPublishesEvent() {
        when(organizationRepository.findById(5L)).thenReturn(Optional.of(org));
        when(venueOwnershipProvider.hasActiveVenues(5L)).thenReturn(false);
        when(scopeRepository.findDistinctActiveUserIdsByOrganizationId(5L)).thenReturn(List.of(10L, 11L));

        service.delete(5L, true);

        assertTrue(org.isDeleted());
        verify(scopeRepository).softDeleteActiveByOrganizationId(
                eq(5L),
                eq(org.getDeletionOperationId()),
                eq(org.getDeletedAt())
        );
        verify(eventPublisher).publishEvent(new OrganizationUsersAccessChangedEvent(List.of(10L, 11L)));
    }

    @Test
    void delete_alreadyDeleted_isIdempotent() {
        org.markDeleted();
        when(organizationRepository.findById(5L)).thenReturn(Optional.of(org));

        service.delete(5L, true);

        verifyNoInteractions(venueOwnershipProvider, scopeRepository, eventPublisher);
    }

    @Test
    void restore_cascadeTrue_restoresScopesAndPublishesEvent() {
        UUID opId = org.markDeleted();
        when(organizationRepository.findById(5L)).thenReturn(Optional.of(org));
        when(organizationRepository.existsByNameIgnoreCaseAndDeletedAtIsNull("Live Arena Corp")).thenReturn(false);
        when(scopeRepository.findDistinctUserIdsByDeletionOperationId(opId)).thenReturn(List.of(7L));

        OrganizationResponse response = service.restore(5L, true);

        assertFalse(org.isDeleted());
        assertEquals(5L, response.id());
        verify(scopeRepository).restoreByOperationId(eq(opId), any(Instant.class));
        verify(eventPublisher).publishEvent(new OrganizationUsersAccessChangedEvent(List.of(7L)));
    }

    @Test
    void restore_notDeleted_throwsEntityNotDeletedException() {
        when(organizationRepository.findById(5L)).thenReturn(Optional.of(org));

        assertThrows(EntityNotDeletedException.class, () -> service.restore(5L, false));
    }

    @Test
    void restore_nameConflict_throwsConflictException() {
        org.markDeleted();
        when(organizationRepository.findById(5L)).thenReturn(Optional.of(org));
        when(organizationRepository.existsByNameIgnoreCaseAndDeletedAtIsNull("Live Arena Corp")).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.restore(5L, true));
        assertTrue(org.isDeleted());
    }
}
