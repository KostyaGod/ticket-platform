package dev.kostya.ticketplatform.auth.services;

import dev.kostya.ticketplatform.auth.dto.request.*;
import dev.kostya.ticketplatform.auth.dto.response.UserPageResponse;
import dev.kostya.ticketplatform.auth.dto.response.UserResponse;
import dev.kostya.ticketplatform.auth.entity.User;
import dev.kostya.ticketplatform.auth.enums.UserStatus;
import dev.kostya.ticketplatform.auth.events.UserDomainEvent;
import dev.kostya.ticketplatform.auth.exception.*;
import dev.kostya.ticketplatform.auth.mapper.UserMapper;
import dev.kostya.ticketplatform.auth.repositories.ScopeRepository;
import dev.kostya.ticketplatform.auth.repositories.UserRepository;
import dev.kostya.ticketplatform.common.dto.base.EntityMetadata;
import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.exception.BadRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock
    private UserRepository repository;
    @Mock
    private ScopeRepository scopeRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private UserMapper mapper;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private UserServiceImpl userService;

    private User activeUser;
    private UserResponse userResponse;

    @BeforeEach
    void setUp() {
        activeUser = new User();
        activeUser.setId(10L);
        activeUser.setUsername("john_doe");
        activeUser.setEmail("john@example.com");
        activeUser.setPasswordHash("hashed-pw");
        activeUser.setRole(Role.ROLE_CLIENT);
        activeUser.setUserStatus(UserStatus.ACTIVE);

        userResponse = new UserResponse(
                10L,
                "john_doe",
                "john@example.com",
                Role.ROLE_CLIENT,
                UserStatus.ACTIVE,
                new EntityMetadata<>(activeUser)
        );
    }

    @Test
    void getProfile_success() {
        when(repository.findByIdAndDeletedAtIsNull(10L)).thenReturn(Optional.of(activeUser));
        when(mapper.toResponse(activeUser)).thenReturn(userResponse);

        UserResponse result = userService.getProfile(10L);

        assertSame(userResponse, result);
    }

    @Test
    void getProfile_notFound_throwsUserNotFoundException() {
        when(repository.findByIdAndDeletedAtIsNull(10L)).thenReturn(Optional.empty());

        assertThrows(UserNotFoundException.class, () -> userService.getProfile(10L));
    }

    @Test
    void updateProfile_success_checksUniquenessOnlyForChangedFields() {
        UpdateProfileRequest request = new UpdateProfileRequest("new_john", "john@example.com");

        when(repository.findByIdAndDeletedAtIsNull(10L)).thenReturn(Optional.of(activeUser));
        when(repository.existsByUsernameAndDeletedAtIsNull("new_john")).thenReturn(false);
        when(mapper.toResponse(activeUser)).thenReturn(userResponse);

        UserResponse result = userService.updateProfile(10L, request);

        assertSame(userResponse, result);
        verify(repository).existsByUsernameAndDeletedAtIsNull("new_john");
        verify(repository, never()).existsByEmailAndDeletedAtIsNull(any());
        verify(mapper).updateEntityFromDto(request, activeUser);
    }

    @Test
    void updateProfile_duplicateEmail_throwsEmailAlreadyExistsException() {
        UpdateProfileRequest request = new UpdateProfileRequest("john_doe", "taken@example.com");

        when(repository.findByIdAndDeletedAtIsNull(10L)).thenReturn(Optional.of(activeUser));
        when(repository.existsByEmailAndDeletedAtIsNull("taken@example.com")).thenReturn(true);

        assertThrows(EmailAlreadyExistsException.class, () -> userService.updateProfile(10L, request));

        verify(mapper, never()).updateEntityFromDto(any(UpdateProfileRequest.class), any());
    }

    @Test
    void create_success_encodesPasswordAndSaves() {
        CreateUserRequest request = new CreateUserRequest(
                "alice", "alice@example.com", "secret123", Role.ROLE_STAFF, UserStatus.ACTIVE
        );
        User newUser = new User();
        newUser.setUsername("alice");
        newUser.setEmail("alice@example.com");

        when(repository.existsByUsernameAndDeletedAtIsNull("alice")).thenReturn(false);
        when(repository.existsByEmailAndDeletedAtIsNull("alice@example.com")).thenReturn(false);
        when(mapper.toEntity(request)).thenReturn(newUser);
        when(passwordEncoder.encode("secret123")).thenReturn("encoded-secret");
        when(mapper.toResponse(newUser)).thenReturn(userResponse);

        UserResponse result = userService.create(request);

        assertSame(userResponse, result);
        assertEquals("encoded-secret", newUser.getPasswordHash());
        verify(repository).save(newUser);
    }

    @Test
    void create_duplicateUsername_throwsUsernameAlreadyExistsException() {
        CreateUserRequest request = new CreateUserRequest(
                "alice", "alice@example.com", "secret123", Role.ROLE_STAFF, UserStatus.ACTIVE
        );
        when(repository.existsByUsernameAndDeletedAtIsNull("alice")).thenReturn(true);

        assertThrows(UsernameAlreadyExistsException.class, () -> userService.create(request));

        verify(repository, never()).save(any());
    }

    @Test
    void create_serverRole_throwsBadRequestException() {
        CreateUserRequest request = new CreateUserRequest(
                "svc", "svc@example.com", "secret123", Role.ROLE_SERVER, UserStatus.ACTIVE
        );

        assertThrows(BadRequestException.class, () -> userService.create(request));

        verifyNoInteractions(repository, mapper, passwordEncoder);
    }

    @Test
    void updateById_whenRoleOrStatusChanges_publishesAccessAttributesChangedEvent() {
        UpdateUserRequest request = new UpdateUserRequest(null, null, Role.ROLE_STAFF, UserStatus.BLOCKED);

        when(repository.findById(10L)).thenReturn(Optional.of(activeUser));
        doAnswer(inv -> {
            activeUser.setRole(Role.ROLE_STAFF);
            activeUser.setUserStatus(UserStatus.BLOCKED);
            return null;
        }).when(mapper).updateEntityFromDto(request, activeUser);
        when(mapper.toResponse(activeUser)).thenReturn(userResponse);

        userService.updateById(10L, request);

        verify(eventPublisher).publishEvent(
                new UserDomainEvent.AccessAttributesChanged(10L, UserStatus.BLOCKED, true)
        );
    }

    @Test
    void updateById_demotingStaffToClient_softDeletesActiveScopes() {
        activeUser.setRole(Role.ROLE_STAFF);
        UpdateUserRequest request = new UpdateUserRequest(null, null, Role.ROLE_CLIENT, null);

        when(repository.findById(10L)).thenReturn(Optional.of(activeUser));
        doAnswer(inv -> {
            activeUser.setRole(Role.ROLE_CLIENT);
            return null;
        }).when(mapper).updateEntityFromDto(request, activeUser);
        when(mapper.toResponse(activeUser)).thenReturn(userResponse);

        userService.updateById(10L, request);

        verify(scopeRepository).softDeleteActiveByUserId(eq(10L), any(UUID.class), any(Instant.class));
        verify(eventPublisher).publishEvent(
                new UserDomainEvent.AccessAttributesChanged(10L, UserStatus.ACTIVE, true)
        );
    }

    @Test
    void updateById_serverRole_throwsBadRequestException() {
        UpdateUserRequest request = new UpdateUserRequest(null, null, Role.ROLE_SERVER, null);

        assertThrows(BadRequestException.class, () -> userService.updateById(10L, request));

        verifyNoInteractions(repository, mapper, eventPublisher);
    }

    @Test
    void updateById_whenRoleAndStatusUnchanged_doesNotPublishEvent() {
        UpdateUserRequest request = new UpdateUserRequest("new_name", null, null, null);

        when(repository.findById(10L)).thenReturn(Optional.of(activeUser));
        when(repository.existsByUsernameAndDeletedAtIsNull("new_name")).thenReturn(false);
        when(mapper.toResponse(activeUser)).thenReturn(userResponse);

        userService.updateById(10L, request);

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void updateById_whenUserIsDeleted_skipsUniquenessAndDoesNotPublishEvent() {
        activeUser.markDeleted();
        UpdateUserRequest request = new UpdateUserRequest("taken_name", "taken@example.com", Role.ROLE_ADMIN, UserStatus.BLOCKED);

        when(repository.findById(10L)).thenReturn(Optional.of(activeUser));
        doAnswer(inv -> {
            activeUser.setRole(Role.ROLE_ADMIN);
            activeUser.setUserStatus(UserStatus.BLOCKED);
            return null;
        }).when(mapper).updateEntityFromDto(request, activeUser);
        when(mapper.toResponse(activeUser)).thenReturn(userResponse);

        userService.updateById(10L, request);

        verify(repository, never()).existsByUsernameAndDeletedAtIsNull(any());
        verify(repository, never()).existsByEmailAndDeletedAtIsNull(any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void deleteById_success_softDeletesUserAndScopesAndPublishesEvent() {
        when(repository.findById(10L)).thenReturn(Optional.of(activeUser));

        userService.deleteById(10L);

        assertTrue(activeUser.isDeleted());
        assertNotNull(activeUser.getDeletionOperationId());
        verify(scopeRepository).softDeleteActiveByUserId(
                eq(10L),
                eq(activeUser.getDeletionOperationId()),
                eq(activeUser.getDeletedAt())
        );
        verify(eventPublisher).publishEvent(new UserDomainEvent.Deleted(10L));
    }

    @Test
    void deleteById_alreadyDeleted_isIdempotent() {
        activeUser.markDeleted();
        when(repository.findById(10L)).thenReturn(Optional.of(activeUser));

        userService.deleteById(10L);

        verifyNoInteractions(scopeRepository, eventPublisher);
    }

    @Test
    void changePasswordById_success() {
        ChangePasswordRequest request = new ChangePasswordRequest("oldPassword1", "newPassword1");
        when(repository.findByIdAndDeletedAtIsNull(10L)).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.matches("oldPassword1", "hashed-pw")).thenReturn(true);
        when(passwordEncoder.encode("newPassword1")).thenReturn("new-hashed-pw");

        userService.changePasswordById(10L, request);

        assertEquals("new-hashed-pw", activeUser.getPasswordHash());
        verify(eventPublisher).publishEvent(new UserDomainEvent.PasswordChanged(10L));
    }

    @Test
    void changePasswordById_samePassword_throwsNewPasswordMatchesOldException() {
        ChangePasswordRequest request = new ChangePasswordRequest("samePassword", "samePassword");

        assertThrows(NewPasswordMatchesOldException.class, () -> userService.changePasswordById(10L, request));

        verifyNoInteractions(repository, passwordEncoder);
    }

    @Test
    void changePasswordById_wrongCurrentPassword_throwsCurrentPasswordMismatchException() {
        ChangePasswordRequest request = new ChangePasswordRequest("wrongOldPass", "newPassword1");
        when(repository.findByIdAndDeletedAtIsNull(10L)).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.matches("wrongOldPass", "hashed-pw")).thenReturn(false);

        assertThrows(CurrentPasswordMismatchException.class, () -> userService.changePasswordById(10L, request));

        verify(passwordEncoder, never()).encode(any());
    }

    @Test
    void changeStatusById_statusChanged_publishesEvent() {
        when(repository.findById(10L)).thenReturn(Optional.of(activeUser));

        userService.changeStatusById(10L, UserStatus.BLOCKED);

        assertEquals(UserStatus.BLOCKED, activeUser.getUserStatus());
        verify(eventPublisher).publishEvent(new UserDomainEvent.AccessAttributesChanged(10L, UserStatus.BLOCKED, false));
    }

    @Test
    void changeStatusById_sameStatus_doesNotPublishEvent() {
        when(repository.findById(10L)).thenReturn(Optional.of(activeUser));

        userService.changeStatusById(10L, UserStatus.ACTIVE);

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void restore_cascadeTrue_restoresScopesAndPublishesEvent() {
        UUID opId = activeUser.markDeleted();
        when(repository.findById(10L)).thenReturn(Optional.of(activeUser));
        when(repository.existsByEmailAndDeletedAtIsNull("john@example.com")).thenReturn(false);
        when(repository.existsByUsernameAndDeletedAtIsNull("john_doe")).thenReturn(false);
        when(mapper.toResponse(activeUser)).thenReturn(userResponse);

        UserResponse result = userService.restore(10L, true);

        assertSame(userResponse, result);
        assertFalse(activeUser.isDeleted());
        verify(scopeRepository).restoreByOperationId(eq(opId), any(Instant.class));
        verify(eventPublisher).publishEvent(new UserDomainEvent.Restored(10L));
    }

    @Test
    void restore_cascadeFalse_doesNotRestoreScopes() {
        activeUser.markDeleted();
        when(repository.findById(10L)).thenReturn(Optional.of(activeUser));
        when(repository.existsByEmailAndDeletedAtIsNull("john@example.com")).thenReturn(false);
        when(repository.existsByUsernameAndDeletedAtIsNull("john_doe")).thenReturn(false);
        when(mapper.toResponse(activeUser)).thenReturn(userResponse);

        userService.restore(10L, false);

        assertFalse(activeUser.isDeleted());
        verifyNoInteractions(scopeRepository);
        verify(eventPublisher).publishEvent(new UserDomainEvent.Restored(10L));
    }

    @Test
    void restore_notDeleted_throwsUserNotDeletedException() {
        when(repository.findById(10L)).thenReturn(Optional.of(activeUser));

        assertThrows(UserNotDeletedException.class, () -> userService.restore(10L, true));
    }

    @Test
    void restore_emailConflict_throwsRestoreUserException() {
        activeUser.markDeleted();
        when(repository.findById(10L)).thenReturn(Optional.of(activeUser));
        when(repository.existsByEmailAndDeletedAtIsNull("john@example.com")).thenReturn(true);

        assertThrows(RestoreUserException.class, () -> userService.restore(10L, true));
        assertTrue(activeUser.isDeleted());
    }

    @Test
    void restore_usernameConflict_throwsRestoreUserException() {
        activeUser.markDeleted();
        when(repository.findById(10L)).thenReturn(Optional.of(activeUser));
        when(repository.existsByEmailAndDeletedAtIsNull("john@example.com")).thenReturn(false);
        when(repository.existsByUsernameAndDeletedAtIsNull("john_doe")).thenReturn(true);

        assertThrows(RestoreUserException.class, () -> userService.restore(10L, true));
        assertTrue(activeUser.isDeleted());
    }

    @Test
    @SuppressWarnings("unchecked")
    void getUsers_returnsMappedPageResponse() {
        PageRequest pageable = PageRequest.of(0, 10);
        Page<User> page = new PageImpl<>(List.of(activeUser), pageable, 1);
        UserFilter filter = new UserFilter("john", null, null, null, null);

        when(repository.findAll(any(Specification.class), eq(pageable))).thenReturn(page);
        when(mapper.toResponse(activeUser)).thenReturn(userResponse);

        UserPageResponse response = userService.getUsers(filter, pageable);

        assertEquals(1, response.users().size());
        assertEquals(1L, response.pageMeta().totalElements());
        assertEquals(0, response.pageMeta().page());
    }
}
