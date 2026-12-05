package dev.kostya.ticketplatform.waitingroom.security;

import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.waitingroom.config.WaitingRoomProperties;
import dev.kostya.ticketplatform.waitingroom.services.QueueTokenService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class QueueTokenFilterTest {

    @Spy
    private WaitingRoomProperties properties = new WaitingRoomProperties();
    @Mock
    private QueueTokenService queueTokenService;
    @Mock
    private FilterChain filterChain;

    @InjectMocks
    private QueueTokenFilter filter;

    @BeforeEach
    void setUp() {
        properties.setEnabled(true);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void doFilter_whenDisabled_bypassesValidation() throws Exception {
        properties.setEnabled(false);
        authenticate(5L, Role.ROLE_CLIENT);
        MockHttpServletRequest request = request("GET", "/tickets/sessions/10/seat-map");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verifyNoInteractions(queueTokenService);
    }

    @ParameterizedTest
    @CsvSource({
            "GET, /tickets/admin/sessions/10/seat-map",
            "POST, /tickets/sessions/10/generate",
            "DELETE, /holds/sessions/10",
            "GET, /holds/sessions/10",
            "GET, /waiting-room/sessions/10/status"
    })
    void doFilter_unprotectedRoutes_bypassValidation(String method, String path) throws Exception {
        authenticate(5L, Role.ROLE_CLIENT);
        MockHttpServletRequest request = request(method, path);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verifyNoInteractions(queueTokenService);
    }

    @Test
    void doFilter_unauthenticatedRequestOnProtectedRoute_delegatesToChainFor401() throws Exception {
        MockHttpServletRequest request = request("GET", "/tickets/sessions/10/seat-map");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verifyNoInteractions(queueTokenService);
    }

    @ParameterizedTest
    @CsvSource({
            "GET, /tickets/sessions/10/seat-map",
            "POST, /holds/sessions/10",
            "POST, /orders/sessions/10/checkout",
            "POST, /orders/sessions/10/cashier/checkout"
    })
    void doFilter_validQueueTokenOnProtectedRoutes_allowsRequest(String method, String path) throws Exception {
        authenticate(5L, Role.ROLE_CLIENT);
        MockHttpServletRequest request = request(method, path);
        request.addHeader(QueueTokenFilter.QUEUE_TOKEN_HEADER, "valid-queue-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        when(queueTokenService.isValidToken("valid-queue-token", 5L, 10L)).thenReturn(true);

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        assertEquals(200, response.getStatus());
    }

    @Test
    void doFilter_missingOrInvalidQueueToken_returns403AndStopsChain() throws Exception {
        authenticate(5L, Role.ROLE_CLIENT);
        MockHttpServletRequest request = request("POST", "/holds/sessions/10");
        request.addHeader(QueueTokenFilter.QUEUE_TOKEN_HEADER, "bad-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        when(queueTokenService.isValidToken("bad-token", 5L, 10L)).thenReturn(false);

        filter.doFilter(request, response, filterChain);

        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString().contains("X-Queue-Token"));
        verifyNoInteractions(filterChain);
    }

    private MockHttpServletRequest request(String method, String servletPath) {
        MockHttpServletRequest req = new MockHttpServletRequest(method, servletPath);
        req.setServletPath(servletPath);
        return req;
    }

    private void authenticate(Long userId, Role role) {
        UserPrincipal principal = new UserPrincipal(userId, role);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())
        );
    }
}