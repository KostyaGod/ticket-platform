package dev.kostya.ticketplatform.auth.services;

import dev.kostya.ticketplatform.auth.dto.request.LoginRequest;
import dev.kostya.ticketplatform.auth.dto.request.RegisterRequest;
import dev.kostya.ticketplatform.auth.entity.User;
import dev.kostya.ticketplatform.auth.enums.UserStatus;
import dev.kostya.ticketplatform.auth.exception.EmailAlreadyExistsException;
import dev.kostya.ticketplatform.auth.exception.InvalidCredentialsException;
import dev.kostya.ticketplatform.auth.exception.UserBlockedException;
import dev.kostya.ticketplatform.auth.exception.UsernameAlreadyExistsException;
import dev.kostya.ticketplatform.auth.mapper.UserMapper;
import dev.kostya.ticketplatform.auth.repositories.UserRepository;
import dev.kostya.ticketplatform.auth.security.AuthUserPrincipal;
import dev.kostya.ticketplatform.auth.security.Session;
import dev.kostya.ticketplatform.auth.security.Tokens;
import dev.kostya.ticketplatform.common.enums.Role;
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
    private AuthUserPrincipal clientPrincipal;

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

        clientPrincipal = new AuthUserPrincipal(id, Role.ROLE_CLIENT, null, List.of());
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
        Tokens tokens = new Tokens(accessToken, refreshToken);
        stubCreateSessionWithTokens(savedClient, clientPrincipal, session, tokens);

        Tokens result = authService.login(request);

        assertSame(tokens, result);
        verify(sessionService).createSession(clientPrincipal);
        verifyNoInteractions(staffAccessService);
        assertAuthentication(clientPrincipal);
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

        AuthUserPrincipal staffPrincipal = new AuthUserPrincipal(2L, Role.ROLE_STAFF, null, List.of());
        LoginRequest request = new LoginRequest("staff@test.com", password);

        when(repository.findByEmailAndDeletedAtIsNull("staff@test.com")).thenReturn(Optional.of(staffUser));
        when(passwordEncoder.matches(password, staffUser.getPasswordHash())).thenReturn(true);

        Session session = createSession(staffUser.getId());
        Tokens tokens = new Tokens(accessToken, refreshToken);
        stubCreateSessionWithTokens(staffUser, staffPrincipal, session, tokens);

        Tokens result = authService.login(request);

        assertSame(tokens, result);
        verify(staffAccessService).loadAndCache(2L);
        verify(sessionService).createSession(staffPrincipal);
        assertAuthentication(staffPrincipal);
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
        Tokens tokens = new Tokens(accessToken, refreshToken);
        stubCreateSessionWithTokens(savedClient, clientPrincipal, session, tokens);

        Tokens result = authService.register(registerRequest);

        assertSame(tokens, result);
        assertEquals("encoded-password", unsavedUser.getPasswordHash());
        assertAuthentication(clientPrincipal);
        verify(sessionService).createSession(clientPrincipal);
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

        stubValidRefreshToken(oldJti, sessionId, id);
        when(repository.findById(id)).thenReturn(Optional.of(savedClient));
        when(mapper.toPrincipal(savedClient)).thenReturn(clientPrincipal);
        when(sessionService.rotateJTI(sessionId)).thenReturn(newJti);

        Tokens tokens = new Tokens(accessToken, refreshToken);
        when(jwtService.generateTokenPair(clientPrincipal, sessionId, newJti)).thenReturn(tokens);

        Tokens result = authService.refresh(refreshToken);

        assertSame(tokens, result);
        assertAuthentication(clientPrincipal);
        verify(sessionService).rotateJTI(sessionId);
        verify(jwtService).generateTokenPair(clientPrincipal, sessionId, newJti);
        verifyNoInteractions(staffAccessService);
    }

    @Test
    void refresh_success_staffReloadsCache() {
        UUID oldJti = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID newJti = UUID.randomUUID();

        savedClient.setRole(Role.ROLE_STAFF);
        AuthUserPrincipal staffPrincipal = new AuthUserPrincipal(id, Role.ROLE_STAFF, null, List.of());

        stubValidRefreshToken(oldJti, sessionId, id);
        when(repository.findById(id)).thenReturn(Optional.of(savedClient));
        when(mapper.toPrincipal(savedClient)).thenReturn(staffPrincipal);
        when(sessionService.rotateJTI(sessionId)).thenReturn(newJti);

        Tokens tokens = new Tokens(accessToken, refreshToken);
        when(jwtService.generateTokenPair(staffPrincipal, sessionId, newJti)).thenReturn(tokens);

        Tokens result = authService.refresh(refreshToken);

        assertSame(tokens, result);
        verify(staffAccessService).loadAndCache(id);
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
        verify(sessionService, never()).rotateJTI(any());
    }

    @Test
    void refresh_shouldThrowException_whenUserNotFound() {
        UUID oldJti = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        stubValidRefreshToken(oldJti, sessionId, id);
        when(repository.findById(id)).thenReturn(Optional.empty());

        assertThrows(InvalidCredentialsException.class, () -> authService.refresh(refreshToken));

        verify(mapper, never()).toPrincipal(any());
        verify(sessionService, never()).rotateJTI(any());
    }

    @Test
    void refresh_shouldThrowException_whenUserIsBlocked() {
        UUID oldJti = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        savedClient.setUserStatus(UserStatus.BLOCKED);

        stubValidRefreshToken(oldJti, sessionId, id);
        when(repository.findById(id)).thenReturn(Optional.of(savedClient));

        assertThrows(UserBlockedException.class, () -> authService.refresh(refreshToken));

        verify(sessionService, never()).rotateJTI(any());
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

        verify(sessionService, never()).rotateJTI(any());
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
            User saved,
            AuthUserPrincipal principal,
            Session session,
            Tokens expectedTokens
    ) {
        when(mapper.toPrincipal(saved)).thenReturn(principal);
        when(sessionService.createSession(principal)).thenReturn(session);
        when(jwtService.generateTokenPair(principal, session.getSessionId(), session.getJti()))
                .thenReturn(expectedTokens);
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

    private void assertAuthentication(AuthUserPrincipal expectedPrincipal) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(authentication);
        assertEquals(expectedPrincipal, authentication.getPrincipal());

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
