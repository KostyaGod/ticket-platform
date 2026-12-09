package dev.kostya.ticketplatform.auth.services;

import dev.kostya.ticketplatform.auth.dto.request.LoginRequest;
import dev.kostya.ticketplatform.auth.dto.request.RegisterRequest;
import dev.kostya.ticketplatform.auth.dto.response.UserAccessResponse;
import dev.kostya.ticketplatform.auth.entity.User;
import dev.kostya.ticketplatform.auth.enums.UserStatus;
import dev.kostya.ticketplatform.auth.exception.EmailAlreadyExistsException;
import dev.kostya.ticketplatform.auth.exception.InvalidCredentialsException;
import dev.kostya.ticketplatform.auth.exception.UserBlockedException;
import dev.kostya.ticketplatform.auth.exception.UsernameAlreadyExistsException;
import dev.kostya.ticketplatform.auth.mapper.UserMapper;
import dev.kostya.ticketplatform.auth.repositories.UserRepository;
import dev.kostya.ticketplatform.auth.security.AuthResult;
import dev.kostya.ticketplatform.auth.security.Session;
import dev.kostya.ticketplatform.auth.security.Tokens;
import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.security.StaffAccessSnapshot;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {
    @Mock
    private JwtService jwtService;
    @Mock
    private SessionService sessionService;
    @Mock
    private StaffAccessService staffAccessService;
    @Mock
    private UserRepository repository;
    @Mock
    private UserMapper mapper;
    @Mock
    private PasswordEncoder passwordEncoder;
    @InjectMocks
    private AuthServiceImpl authService;

    private final Long id = 1L;
    private final String username = "testuser";
    private final String email = "test@test.com";
    private final String password = "password";
    private final String accessToken = "access-token";
    private final String refreshToken = "refresh-token";

    private RegisterRequest registerRequest;
    private User unsavedUser;
    private User savedClient;
    private UserPrincipal clientPrincipal;

    private static Stream<LoginRequest> loginRequests() {
        return Stream.of(
                new LoginRequest("test@test.com", "password"),
                new LoginRequest("testuser", "password")
        );
    }

    @BeforeEach
    void setUp() {
        registerRequest = new RegisterRequest(username, email, password);

        unsavedUser = new User();
        unsavedUser.setUsername(username);
        unsavedUser.setEmail(email);

        savedClient = new User();
        savedClient.setId(id);
        savedClient.setUsername(username);
        savedClient.setEmail(email);
        savedClient.setPasswordHash("encoded-password");
        savedClient.setRole(Role.ROLE_CLIENT);
        savedClient.setUserStatus(UserStatus.ACTIVE);

        clientPrincipal = new UserPrincipal(id, Role.ROLE_CLIENT, null, List.of());
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @MethodSource("loginRequests")
    void login_success_clientDoesNotLoadStaffCache(LoginRequest request) {
        stubLoginLookup(request, Optional.of(savedClient));
        when(passwordEncoder.matches(request.password(), savedClient.getPasswordHash())).thenReturn(true);

        Session session = createSession(savedClient.getId());
        UserPrincipal authPrincipal = new UserPrincipal(id, Role.ROLE_CLIENT, session.getSessionId(), List.of());
        Tokens tokens = new Tokens(accessToken, refreshToken);
        AuthResult expected = new AuthResult(tokens, UserAccessResponse.from(authPrincipal));
        stubCreateSessionWithTokens(clientPrincipal, authPrincipal, session, tokens);

        AuthResult result = authService.login(request);

        assertEquals(expected, result);
        verify(sessionService).createSession(principalEq(clientPrincipal));
        verifyNoInteractions(staffAccessService);
        assertAuthentication(authPrincipal);
    }

    @Test
    void login_success_staffLoadsAndCachesAccessSnapshot() {
        User staffUser = new User();
        staffUser.setId(2L);
        staffUser.setUsername("staffuser");
        staffUser.setEmail("staff@test.com");
        staffUser.setPasswordHash("encoded-password");
        staffUser.setRole(Role.ROLE_STAFF);
        staffUser.setUserStatus(UserStatus.ACTIVE);

        StaffAccessSnapshot snapshot = new StaffAccessSnapshot(2L, Role.ROLE_STAFF, true, List.of());
        UserPrincipal basePrincipal = new UserPrincipal(2L, Role.ROLE_STAFF, null, snapshot.scopes());
        LoginRequest request = new LoginRequest("staff@test.com", password);

        when(repository.findByEmailAndDeletedAtIsNull("staff@test.com")).thenReturn(Optional.of(staffUser));
        when(passwordEncoder.matches(password, staffUser.getPasswordHash())).thenReturn(true);
        when(staffAccessService.loadAndCache(2L)).thenReturn(snapshot);

        Session session = createSession(staffUser.getId());
        UserPrincipal authPrincipal = new UserPrincipal(2L, Role.ROLE_STAFF, session.getSessionId(), snapshot.scopes());
        Tokens tokens = new Tokens(accessToken, refreshToken);
        AuthResult expected = new AuthResult(tokens, UserAccessResponse.from(authPrincipal));
        stubCreateSessionWithTokens(basePrincipal, authPrincipal, session, tokens);

        AuthResult result = authService.login(request);

        assertEquals(expected, result);
        verify(staffAccessService).loadAndCache(2L);
        verify(sessionService).createSession(principalEq(basePrincipal));
        assertAuthentication(authPrincipal);
    }

    @ParameterizedTest
    @MethodSource("loginRequests")
    void login_shouldThrowException_whenUserNotFound(LoginRequest request) {
        stubLoginLookup(request, Optional.empty());

        assertThrows(InvalidCredentialsException.class, () -> authService.login(request));

        verifyNoInteractions(passwordEncoder, mapper, sessionService, staffAccessService, jwtService);
    }

    @ParameterizedTest
    @MethodSource("loginRequests")
    void login_shouldThrowException_whenPasswordIsInvalid(LoginRequest request) {
        stubLoginLookup(request, Optional.of(savedClient));
        when(passwordEncoder.matches(request.password(), savedClient.getPasswordHash())).thenReturn(false);

        assertThrows(InvalidCredentialsException.class, () -> authService.login(request));

        verifyNoInteractions(mapper, sessionService, staffAccessService, jwtService);
    }

    @ParameterizedTest
    @MethodSource("loginRequests")
    void login_shouldThrowException_whenUserBlocked(LoginRequest request) {
        savedClient.setUserStatus(UserStatus.BLOCKED);
        stubLoginLookup(request, Optional.of(savedClient));
        when(passwordEncoder.matches(request.password(), savedClient.getPasswordHash())).thenReturn(true);

        assertThrows(UserBlockedException.class, () -> authService.login(request));

        verifyNoInteractions(mapper, sessionService, staffAccessService, jwtService);
    }

    @Test
    void register_success() {
        when(repository.existsByEmailAndDeletedAtIsNull(registerRequest.email())).thenReturn(false);
        when(repository.existsByUsernameAndDeletedAtIsNull(registerRequest.username())).thenReturn(false);
        when(mapper.toEntity(registerRequest)).thenReturn(unsavedUser);
        when(passwordEncoder.encode(registerRequest.password())).thenReturn("encoded-password");
        when(repository.save(unsavedUser)).thenReturn(savedClient);

        Session session = createSession(savedClient.getId());
        UserPrincipal authPrincipal = new UserPrincipal(id, Role.ROLE_CLIENT, session.getSessionId(), List.of());
        Tokens tokens = new Tokens(accessToken, refreshToken);
        AuthResult expected = new AuthResult(tokens, UserAccessResponse.from(authPrincipal));
        stubCreateSessionWithTokens(clientPrincipal, authPrincipal, session, tokens);

        AuthResult result = authService.register(registerRequest);

        assertEquals(expected, result);
        assertEquals("encoded-password", unsavedUser.getPasswordHash());
        assertAuthentication(authPrincipal);
        verify(sessionService).createSession(principalEq(clientPrincipal));
        verifyNoInteractions(staffAccessService);
    }

    @Test
    void register_shouldThrowException_whenEmailAlreadyExists() {
        when(repository.existsByEmailAndDeletedAtIsNull(registerRequest.email())).thenReturn(true);

        assertThrows(EmailAlreadyExistsException.class, () -> authService.register(registerRequest));

        verify(repository).existsByEmailAndDeletedAtIsNull(registerRequest.email());
        verify(repository, never()).save(any());
    }

    @Test
    void register_shouldThrowException_whenUsernameAlreadyExists() {
        when(repository.existsByEmailAndDeletedAtIsNull(registerRequest.email())).thenReturn(false);
        when(repository.existsByUsernameAndDeletedAtIsNull(registerRequest.username())).thenReturn(true);

        assertThrows(UsernameAlreadyExistsException.class, () -> authService.register(registerRequest));

        verify(repository).existsByEmailAndDeletedAtIsNull(registerRequest.email());
        verify(repository).existsByUsernameAndDeletedAtIsNull(registerRequest.username());
        verify(repository, never()).save(any());
    }

    @Test
    void refresh_success_client() {
        UUID oldJti = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID newJti = UUID.randomUUID();
        UserPrincipal expectedPrincipal = new UserPrincipal(id, Role.ROLE_CLIENT, sessionId, List.of());

        stubValidRefreshToken(oldJti, sessionId, id);
        when(repository.findById(id)).thenReturn(Optional.of(savedClient));
        when(sessionService.rotateJTI(sessionId, oldJti)).thenReturn(Optional.of(newJti));

        Tokens tokens = new Tokens(accessToken, refreshToken);
        AuthResult expected = new AuthResult(tokens, UserAccessResponse.from(expectedPrincipal));
        when(jwtService.generateTokenPair(principalEq(expectedPrincipal), eq(sessionId), eq(newJti)))
                .thenReturn(tokens);

        AuthResult result = authService.refresh(refreshToken);

        assertEquals(expected, result);
        assertAuthentication(expectedPrincipal);
        verify(sessionService).rotateJTI(sessionId, oldJti);
        verify(jwtService).generateTokenPair(principalEq(expectedPrincipal), eq(sessionId), eq(newJti));
        verifyNoInteractions(staffAccessService);
    }

    @Test
    void refresh_success_staffReloadsCache() {
        UUID oldJti = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID newJti = UUID.randomUUID();

        savedClient.setRole(Role.ROLE_STAFF);
        StaffAccessSnapshot snapshot = new StaffAccessSnapshot(id, Role.ROLE_STAFF, true, List.of());
        UserPrincipal staffPrincipal = new UserPrincipal(id, Role.ROLE_STAFF, sessionId, snapshot.scopes());

        stubValidRefreshToken(oldJti, sessionId, id);
        when(repository.findById(id)).thenReturn(Optional.of(savedClient));
        when(staffAccessService.loadAndCache(id)).thenReturn(snapshot);
        when(sessionService.rotateJTI(sessionId, oldJti)).thenReturn(Optional.of(newJti));

        Tokens tokens = new Tokens(accessToken, refreshToken);
        AuthResult expected = new AuthResult(tokens, UserAccessResponse.from(staffPrincipal));
        when(jwtService.generateTokenPair(principalEq(staffPrincipal), eq(sessionId), eq(newJti)))
                .thenReturn(tokens);

        AuthResult result = authService.refresh(refreshToken);

        assertEquals(expected, result);
        assertAuthentication(staffPrincipal);
        verify(staffAccessService).loadAndCache(id);
    }

    @Test
    void refresh_shouldThrowException_whenConcurrentRotationFails() {
        UUID oldJti = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        stubValidRefreshToken(oldJti, sessionId, id);
        when(repository.findById(id)).thenReturn(Optional.of(savedClient));
        when(sessionService.rotateJTI(sessionId, oldJti)).thenReturn(Optional.empty());

        assertThrows(InvalidCredentialsException.class, () -> authService.refresh(refreshToken));

        verify(jwtService, never()).generateTokenPair(any(), any(), any());
    }

    @Test
    void refresh_shouldThrowException_whenRefreshTokenInvalid() {
        when(jwtService.validateRefresh("invalid-refresh-token")).thenReturn(false);

        assertThrows(InvalidCredentialsException.class, () -> authService.refresh("invalid-refresh-token"));

        verifyNoInteractions(sessionService, repository, mapper, staffAccessService);
    }

    @Test
    void refresh_shouldThrowException_whenSessionIsInvalid() {
        UUID oldJti = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        when(jwtService.validateRefresh(refreshToken)).thenReturn(true);
        when(jwtService.extractJTI(refreshToken)).thenReturn(oldJti);
        when(jwtService.extractSessionIdRefresh(refreshToken)).thenReturn(sessionId);
        when(sessionService.validate(sessionId, oldJti)).thenReturn(false);

        assertThrows(InvalidCredentialsException.class, () -> authService.refresh(refreshToken));

        verifyNoInteractions(repository, mapper, staffAccessService);
        verify(sessionService, never()).rotateJTI(any(), any());
    }

    @Test
    void refresh_shouldThrowException_whenUserNotFound() {
        UUID oldJti = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        stubValidRefreshToken(oldJti, sessionId, id);
        when(repository.findById(id)).thenReturn(Optional.empty());

        assertThrows(InvalidCredentialsException.class, () -> authService.refresh(refreshToken));

        verify(sessionService, never()).rotateJTI(any(), any());
    }

    @Test
    void refresh_shouldThrowException_whenUserIsBlocked() {
        UUID oldJti = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        savedClient.setUserStatus(UserStatus.BLOCKED);

        stubValidRefreshToken(oldJti, sessionId, id);
        when(repository.findById(id)).thenReturn(Optional.of(savedClient));

        assertThrows(UserBlockedException.class, () -> authService.refresh(refreshToken));

        verify(sessionService, never()).rotateJTI(any(), any());
        verifyNoInteractions(staffAccessService);
    }

    @Test
    void refresh_shouldThrowException_whenUserIsDeleted() {
        UUID oldJti = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        savedClient.markDeleted();

        stubValidRefreshToken(oldJti, sessionId, id);
        when(repository.findById(id)).thenReturn(Optional.of(savedClient));

        assertThrows(UserBlockedException.class, () -> authService.refresh(refreshToken));

        verify(sessionService, never()).rotateJTI(any(), any());
        verifyNoInteractions(staffAccessService);
    }

    @Test
    void logout_success() {
        UUID oldJti = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        stubValidRefreshToken(oldJti, sessionId, id);

        authService.logout(refreshToken);

        verify(sessionService).deleteSession(sessionId, id);
    }

    @Test
    void logout_shouldThrowException_whenRefreshTokenInvalid() {
        when(jwtService.validateRefresh(refreshToken)).thenReturn(false);

        assertThrows(InvalidCredentialsException.class, () -> authService.logout(refreshToken));

        verifyNoInteractions(sessionService);
    }

    @Test
    void logout_shouldThrowException_whenSessionIsInvalid() {
        UUID oldJti = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        when(jwtService.validateRefresh(refreshToken)).thenReturn(true);
        when(jwtService.extractJTI(refreshToken)).thenReturn(oldJti);
        when(jwtService.extractSessionIdRefresh(refreshToken)).thenReturn(sessionId);
        when(sessionService.validate(sessionId, oldJti)).thenReturn(false);

        assertThrows(InvalidCredentialsException.class, () -> authService.logout(refreshToken));

        verify(sessionService, never()).deleteSession(any(), any());
    }

    private void stubLoginLookup(LoginRequest request, Optional<User> userOptional) {
        if (request.login().contains("@")) {
            when(repository.findByEmailAndDeletedAtIsNull(request.login())).thenReturn(userOptional);
        } else {
            when(repository.findByUsernameAndDeletedAtIsNull(request.login())).thenReturn(userOptional);
        }
    }

    private void stubValidRefreshToken(UUID jti, UUID sessionId, Long userId) {
        when(jwtService.validateRefresh(refreshToken)).thenReturn(true);
        when(jwtService.extractJTI(refreshToken)).thenReturn(jti);
        when(jwtService.extractSessionIdRefresh(refreshToken)).thenReturn(sessionId);
        when(sessionService.validate(sessionId, jti)).thenReturn(true);
        when(jwtService.extractUserIdRefresh(refreshToken)).thenReturn(userId);
    }

    private void stubCreateSessionWithTokens(
            UserPrincipal basePrincipal,
            UserPrincipal authPrincipal,
            Session session,
            Tokens expectedTokens
    ) {
        when(sessionService.createSession(principalEq(basePrincipal)))
                .thenReturn(session);
        when(jwtService.generateTokenPair(
                principalEq(authPrincipal),
                eq(session.getSessionId()),
                eq(session.getJti())
        )).thenReturn(expectedTokens);
    }

    private Session createSession(Long userId) {
        return new Session(
                UUID.randomUUID(),
                userId,
                UUID.randomUUID(),
                System.currentTimeMillis(),
                System.currentTimeMillis() + 60_000
        );
    }

    private static UserPrincipal principalEq(UserPrincipal expected) {
        return argThat(actual -> actual != null
                && Objects.equals(expected.getId(), actual.getId())
                && expected.getRole() == actual.getRole()
                && Objects.equals(expected.getSessionId(), actual.getSessionId())
                && Objects.equals(expected.getScopes(), actual.getScopes()));
    }

    private void assertAuthentication(UserPrincipal expectedPrincipal) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(authentication);

        assertThat(authentication.getPrincipal())
                .usingRecursiveComparison()
                .ignoringFields("authorities")
                .isEqualTo(expectedPrincipal);

        List<String> actualRoles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
        List<String> expectedRoles = expectedPrincipal.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();

        assertThat(actualRoles)
                .containsExactlyInAnyOrderElementsOf(expectedRoles);
    }
}