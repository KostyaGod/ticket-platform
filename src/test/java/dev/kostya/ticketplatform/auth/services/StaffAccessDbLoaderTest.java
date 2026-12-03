package dev.kostya.ticketplatform.auth.services;

import dev.kostya.ticketplatform.auth.entity.User;
import dev.kostya.ticketplatform.auth.enums.UserStatus;
import dev.kostya.ticketplatform.auth.repositories.ScopeRepository;
import dev.kostya.ticketplatform.auth.repositories.UserRepository;
import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.enums.ScopedRole;
import dev.kostya.ticketplatform.common.security.AccessScope;
import dev.kostya.ticketplatform.common.security.StaffAccessSnapshot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StaffAccessDbLoaderTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private ScopeRepository scopeRepository;

    @InjectMocks
    private StaffAccessDbLoader loader;

    @Test
    void loadFromDb_userNotFound_returnsInactiveClientSnapshot() {
        when(userRepository.findById(10L)).thenReturn(Optional.empty());

        StaffAccessSnapshot snapshot = loader.loadFromDb(10L);

        assertFalse(snapshot.active());
        assertEquals(Role.ROLE_CLIENT, snapshot.role());
        assertTrue(snapshot.scopes().isEmpty());
        verifyNoInteractions(scopeRepository);
    }

    @Test
    void loadFromDb_blockedUser_returnsInactiveSnapshot() {
        User user = new User();
        user.setId(10L);
        user.setRole(Role.ROLE_STAFF);
        user.setUserStatus(UserStatus.BLOCKED);

        when(userRepository.findById(10L)).thenReturn(Optional.of(user));

        StaffAccessSnapshot snapshot = loader.loadFromDb(10L);

        assertFalse(snapshot.active());
        assertEquals(Role.ROLE_STAFF, snapshot.role());
        assertTrue(snapshot.scopes().isEmpty());
        verifyNoInteractions(scopeRepository);
    }

    @Test
    void loadFromDb_deletedUser_returnsInactiveSnapshot() {
        User user = new User();
        user.setId(10L);
        user.setRole(Role.ROLE_ADMIN);
        user.setUserStatus(UserStatus.ACTIVE);
        user.markDeleted();

        when(userRepository.findById(10L)).thenReturn(Optional.of(user));

        StaffAccessSnapshot snapshot = loader.loadFromDb(10L);

        assertFalse(snapshot.active());
        verifyNoInteractions(scopeRepository);
    }

    @Test
    void loadFromDb_activeStaff_loadsScopesFromRepository() {
        User user = new User();
        user.setId(10L);
        user.setRole(Role.ROLE_STAFF);
        user.setUserStatus(UserStatus.ACTIVE);

        List<AccessScope> scopes = List.of(new AccessScope(1L, 2L, ScopedRole.CASHIER));
        when(userRepository.findById(10L)).thenReturn(Optional.of(user));
        when(scopeRepository.findActiveAccessScopesByUserId(10L)).thenReturn(scopes);

        StaffAccessSnapshot snapshot = loader.loadFromDb(10L);

        assertTrue(snapshot.active());
        assertEquals(Role.ROLE_STAFF, snapshot.role());
        assertEquals(scopes, snapshot.scopes());
    }

    @Test
    void loadFromDb_activeAdmin_doesNotQueryScopes() {
        User user = new User();
        user.setId(10L);
        user.setRole(Role.ROLE_ADMIN);
        user.setUserStatus(UserStatus.ACTIVE);

        when(userRepository.findById(10L)).thenReturn(Optional.of(user));

        StaffAccessSnapshot snapshot = loader.loadFromDb(10L);

        assertTrue(snapshot.active());
        assertEquals(Role.ROLE_ADMIN, snapshot.role());
        assertTrue(snapshot.scopes().isEmpty());
        verifyNoInteractions(scopeRepository);
    }
}
