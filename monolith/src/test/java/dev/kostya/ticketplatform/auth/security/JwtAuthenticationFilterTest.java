package dev.kostya.ticketplatform.auth.security;

import dev.kostya.ticketplatform.auth.services.CookieService;
import dev.kostya.ticketplatform.auth.services.JwtService;
import dev.kostya.ticketplatform.auth.services.StaffAccessService;
import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.enums.ScopedRole;
import dev.kostya.ticketplatform.common.security.AccessScope;
import dev.kostya.ticketplatform.common.security.StaffAccessSnapshot;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    @Mock
    private JwtService jwtService;
    @Mock
    private CookieService cookieService;
    @Mock
    private StaffAccessService staffAccessService;
    @Mock
    private FilterChain filterChain;

    @InjectMocks
    private JwtAuthenticationFilter filter;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void doFilterInternal_noToken_continuesChainWithoutAuthentication() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        when(cookieService.extractAccessToken(request)).thenReturn(Optional.empty());

        filter.doFilter(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(request, response);
        verifyNoInteractions(jwtService, staffAccessService);
    }

    @Test
    void doFilterInternal_clientBearerToken_authenticatesStatelesslyWithoutStaffCacheLookup() throws Exception {
        UUID sessionId = UUID.randomUUID();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer client-jwt");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(jwtService.extractTokenIdentity("client-jwt"))
                .thenReturn(Optional.of(new TokenIdentity(5L, Role.ROLE_CLIENT, sessionId)));

        filter.doFilter(request, response, filterChain);

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(auth);
        UserPrincipal principal = assertInstanceOf(UserPrincipal.class, auth.getPrincipal());
        assertEquals(5L, principal.getId());
        assertEquals(Role.ROLE_CLIENT, principal.getRole());
        assertEquals(sessionId, principal.getSessionId());
        assertTrue(principal.getScopes().isEmpty());
        verifyNoInteractions(staffAccessService);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void doFilterInternal_staffCookieToken_resolvesScopesFromStaffAccessService() throws Exception {
        UUID sessionId = UUID.randomUUID();
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        AccessScope managerScope = new AccessScope(10L, null, ScopedRole.MANAGER);
        when(cookieService.extractAccessToken(request)).thenReturn(Optional.of("staff-jwt"));
        when(jwtService.extractTokenIdentity("staff-jwt"))
                .thenReturn(Optional.of(new TokenIdentity(7L, Role.ROLE_STAFF, sessionId)));
        when(staffAccessService.resolve(7L))
                .thenReturn(new StaffAccessSnapshot(7L, Role.ROLE_STAFF, true, List.of(managerScope)));

        filter.doFilter(request, response, filterChain);

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(auth);
        UserPrincipal principal = assertInstanceOf(UserPrincipal.class, auth.getPrincipal());
        assertEquals(7L, principal.getId());
        assertEquals(List.of(managerScope), principal.getScopes());
        assertTrue(principal.canPerformOnOrganization(10L, Permission.EVENT_WRITE));
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void doFilterInternal_inactiveStaff_doesNotAuthenticate() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer blocked-staff-jwt");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(jwtService.extractTokenIdentity("blocked-staff-jwt"))
                .thenReturn(Optional.of(new TokenIdentity(7L, Role.ROLE_STAFF, UUID.randomUUID())));
        when(staffAccessService.resolve(7L))
                .thenReturn(StaffAccessSnapshot.inactive(7L, Role.ROLE_STAFF));

        filter.doFilter(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void doFilterInternal_roleMismatchBetweenTokenAndSnapshot_doesNotAuthenticate() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer stale-role-jwt");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(jwtService.extractTokenIdentity("stale-role-jwt"))
                .thenReturn(Optional.of(new TokenIdentity(7L, Role.ROLE_ADMIN, UUID.randomUUID())));
        when(staffAccessService.resolve(7L))
                .thenReturn(new StaffAccessSnapshot(7L, Role.ROLE_STAFF, true, List.of()));

        filter.doFilter(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void doFilterInternal_staffAccessServiceThrows_continuesUnauthenticated() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer staff-jwt");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(jwtService.extractTokenIdentity("staff-jwt"))
                .thenReturn(Optional.of(new TokenIdentity(7L, Role.ROLE_STAFF, UUID.randomUUID())));
        when(staffAccessService.resolve(7L)).thenThrow(new RuntimeException("Redis timeout"));

        filter.doFilter(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(request, response);
    }
}
