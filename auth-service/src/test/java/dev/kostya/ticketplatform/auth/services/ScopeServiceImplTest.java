package dev.kostya.ticketplatform.auth.services;

import dev.kostya.ticketplatform.auth.dto.request.ScopeAssignRequest;
import dev.kostya.ticketplatform.auth.dto.response.ScopeResponse;
import dev.kostya.ticketplatform.auth.entity.Organization;
import dev.kostya.ticketplatform.auth.entity.Scope;
import dev.kostya.ticketplatform.auth.entity.User;
import dev.kostya.ticketplatform.auth.events.ScopeDomainEvent;
import dev.kostya.ticketplatform.auth.integration.VenueOwnershipProvider;
import dev.kostya.ticketplatform.auth.repositories.OrganizationRepository;
import dev.kostya.ticketplatform.auth.repositories.ScopeRepository;
import dev.kostya.ticketplatform.auth.repositories.UserRepository;
import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.enums.ScopedRole;
import dev.kostya.ticketplatform.common.exception.BadRequestException;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ScopeServiceImplTest {

    @Mock
    private ScopeRepository scopeRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private OrganizationRepository organizationRepository;
    @Mock
    private VenueOwnershipProvider venueOwnershipProvider;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private ScopeServiceImpl scopeService;

    private User staffUser;
    private Organization organization;

    @BeforeEach
    void setUp() {
        staffUser = new User();
        staffUser.setId(10L);
        staffUser.setRole(Role.ROLE_STAFF);

        organization = new Organization();
        organization.setId(100L);
        organization.setName("Arena Group");
    }

    @Test
    void getUserScopes_success() {
        Scope scope = new Scope();
        scope.setId(1L);
        scope.setUser(staffUser);
        scope.setOrganization(organization);
        scope.setScopedRole(ScopedRole.MANAGER);

        when(userRepository.existsByIdAndDeletedAtIsNull(10L)).thenReturn(true);
        when(scopeRepository.findAllActiveByUserId(10L)).thenReturn(List.of(scope));

        List<ScopeResponse> result = scopeService.getUserScopes(10L);

        assertEquals(1, result.size());
        assertEquals(ScopedRole.MANAGER, result.getFirst().scopedRole());
        assertEquals("Arena Group", result.getFirst().organizationName());
    }

    @Test
    void getUserScopes_userNotFound_throwsEntityNotFoundException() {
        when(userRepository.existsByIdAndDeletedAtIsNull(10L)).thenReturn(false);

        assertThrows(EntityNotFoundException.class, () -> scopeService.getUserScopes(10L));
    }

    @Test
    void assignScope_organizationLevelManager_success() {
        ScopeAssignRequest request = new ScopeAssignRequest(100L, null, ScopedRole.MANAGER);

        when(userRepository.findById(10L)).thenReturn(Optional.of(staffUser));
        when(organizationRepository.findByIdAndDeletedAtIsNull(100L)).thenReturn(Optional.of(organization));
        when(scopeRepository.existsByUserIdAndOrganizationIdAndVenueIdIsNullAndScopedRoleAndDeletedAtIsNull(
                10L, 100L, ScopedRole.MANAGER)).thenReturn(false);
        when(scopeRepository.save(any(Scope.class))).thenAnswer(inv -> {
            Scope s = inv.getArgument(0);
            s.setId(55L);
            return s;
        });

        ScopeResponse response = scopeService.assignScope(10L, request);

        assertEquals(55L, response.id());
        assertEquals(10L, response.userId());
        assertEquals(100L, response.organizationId());
        assertNull(response.venueId());
        assertEquals(ScopedRole.MANAGER, response.scopedRole());
        verify(eventPublisher).publishEvent(new ScopeDomainEvent.Assigned(10L));
    }

    @Test
    void assignScope_venueLevelCashier_success() {
        ScopeAssignRequest request = new ScopeAssignRequest(100L, 200L, ScopedRole.CASHIER);

        when(userRepository.findById(10L)).thenReturn(Optional.of(staffUser));
        when(organizationRepository.findByIdAndDeletedAtIsNull(100L)).thenReturn(Optional.of(organization));
        when(venueOwnershipProvider.findActiveVenueOrganizationId(200L)).thenReturn(Optional.of(100L));
        when(scopeRepository.existsByUserIdAndOrganizationIdAndVenueIdAndScopedRoleAndDeletedAtIsNull(
                10L, 100L, 200L, ScopedRole.CASHIER)).thenReturn(false);
        when(scopeRepository.save(any(Scope.class))).thenAnswer(inv -> {
            Scope s = inv.getArgument(0);
            s.setId(56L);
            return s;
        });

        ScopeResponse response = scopeService.assignScope(10L, request);

        assertEquals(56L, response.id());
        assertEquals(200L, response.venueId());
        verify(eventPublisher).publishEvent(new ScopeDomainEvent.Assigned(10L));
    }

    @Test
    void assignScope_nonStaffUser_throwsBadRequestException() {
        staffUser.setRole(Role.ROLE_CLIENT);
        ScopeAssignRequest request = new ScopeAssignRequest(100L, null, ScopedRole.MANAGER);

        when(userRepository.findById(10L)).thenReturn(Optional.of(staffUser));

        assertThrows(BadRequestException.class, () -> scopeService.assignScope(10L, request));
        verifyNoInteractions(organizationRepository, scopeRepository, eventPublisher);
    }

    @Test
    void assignScope_cashierWithoutVenueId_throwsBadRequestException() {
        ScopeAssignRequest request = new ScopeAssignRequest(100L, null, ScopedRole.CASHIER);

        when(userRepository.findById(10L)).thenReturn(Optional.of(staffUser));

        assertThrows(BadRequestException.class, () -> scopeService.assignScope(10L, request));
        verifyNoInteractions(organizationRepository, scopeRepository, eventPublisher);
    }

    @Test
    void assignScope_venueBelongsToDifferentOrg_throwsBadRequestException() {
        ScopeAssignRequest request = new ScopeAssignRequest(100L, 200L, ScopedRole.CASHIER);

        when(userRepository.findById(10L)).thenReturn(Optional.of(staffUser));
        when(organizationRepository.findByIdAndDeletedAtIsNull(100L)).thenReturn(Optional.of(organization));
        when(venueOwnershipProvider.findActiveVenueOrganizationId(200L)).thenReturn(Optional.of(999L));

        assertThrows(BadRequestException.class, () -> scopeService.assignScope(10L, request));
        verify(scopeRepository, never()).save(any());
    }

    @Test
    void assignScope_duplicateScope_throwsConflictException() {
        ScopeAssignRequest request = new ScopeAssignRequest(100L, null, ScopedRole.MANAGER);

        when(userRepository.findById(10L)).thenReturn(Optional.of(staffUser));
        when(organizationRepository.findByIdAndDeletedAtIsNull(100L)).thenReturn(Optional.of(organization));
        when(scopeRepository.existsByUserIdAndOrganizationIdAndVenueIdIsNullAndScopedRoleAndDeletedAtIsNull(
                10L, 100L, ScopedRole.MANAGER)).thenReturn(true);

        assertThrows(ConflictException.class, () -> scopeService.assignScope(10L, request));
        verify(scopeRepository, never()).save(any());
    }

    @Test
    void assignScope_deletedUser_throwsEntityNotFoundException() {
        staffUser.markDeleted();
        ScopeAssignRequest request = new ScopeAssignRequest(100L, null, ScopedRole.MANAGER);
        when(userRepository.findById(10L)).thenReturn(Optional.of(staffUser));

        assertThrows(EntityNotFoundException.class, () -> scopeService.assignScope(10L, request));
    }

    @Test
    void revokeScope_success_marksDeletedAndPublishesEvent() {
        Scope scope = new Scope();
        scope.setId(55L);
        scope.setUser(staffUser);
        scope.setOrganization(organization);
        scope.setScopedRole(ScopedRole.MANAGER);

        when(scopeRepository.findByIdAndDeletedAtIsNull(55L)).thenReturn(Optional.of(scope));

        scopeService.revokeScope(10L, 55L);

        assertTrue(scope.isDeleted());
        verify(eventPublisher).publishEvent(new ScopeDomainEvent.Revoked(10L));
    }

    @Test
    void revokeScope_belongsToAnotherUser_throwsEntityNotFoundException() {
        User otherUser = new User();
        otherUser.setId(99L);

        Scope scope = new Scope();
        scope.setId(55L);
        scope.setUser(otherUser);
        scope.setOrganization(organization);
        scope.setScopedRole(ScopedRole.MANAGER);

        when(scopeRepository.findByIdAndDeletedAtIsNull(55L)).thenReturn(Optional.of(scope));

        assertThrows(EntityNotFoundException.class, () -> scopeService.revokeScope(10L, 55L));
        assertFalse(scope.isDeleted());
        verifyNoInteractions(eventPublisher);
    }
}
