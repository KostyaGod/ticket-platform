package dev.kostya.ticketplatform.common.security;

import dev.kostya.ticketplatform.common.enums.Role;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.UUID;

@Slf4j
@Component
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class GatewayTrustAuthFilter extends OncePerRequestFilter {
    private static final String INTERNAL_PATH_PREFIX = "/internal/";

    private final byte[] expectedSecretBytes;

    public GatewayTrustAuthFilter(
            @Value("${app.security.internal-secret:dev-internal-secret-change-in-production}")
            String internalSecret
    ) {
        this.expectedSecretBytes = internalSecret.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (SecurityContextHolder.getContext().getAuthentication() != null) {
            filterChain.doFilter(request, response);
            return;
        }

        String providedSecret = request.getHeader(GatewayHeaders.INTERNAL_SECRET);
        if (!isValidSecret(providedSecret)) {
            filterChain.doFilter(request, response);
            return;
        }

        String userIdHeader = request.getHeader(GatewayHeaders.USER_ID);
        String roleHeader = request.getHeader(GatewayHeaders.USER_ROLE);
        if (userIdHeader != null || roleHeader != null) {
            authenticateFromUserHeaders(userIdHeader, roleHeader, request);
        } else if (request.getServletPath().startsWith(INTERNAL_PATH_PREFIX)) {
            authenticateInternalService();
        }

        filterChain.doFilter(request, response);
    }

    private void authenticateFromUserHeaders(
            String userIdHeader,
            String roleHeader,
            HttpServletRequest request
    ) {
        try {
            Long userId = Long.valueOf(userIdHeader.trim());
            Role role = Role.valueOf(roleHeader.trim());
            String sessionHeader = request.getHeader(GatewayHeaders.SESSION_ID);
            UUID sessionId = (sessionHeader != null && !sessionHeader.isBlank())
                    ? UUID.fromString(sessionHeader.trim())
                    : null;
            List<AccessScope> scopes = GatewayHeaders.decodeScopes(
                    request.getHeader(GatewayHeaders.USER_SCOPES)
            );

            UserPrincipal principal = new UserPrincipal(userId, role, sessionId, scopes);
            setAuthentication(principal);
        } catch (IllegalArgumentException ex) {
            log.warn("Failed to parse trusted gateway auth headers: {}", ex.getMessage());
        }
    }

    private void authenticateInternalService() {
        UserPrincipal servicePrincipal = new UserPrincipal(0L, Role.ROLE_SERVER);
        setAuthentication(servicePrincipal);
    }

    private void setAuthentication(UserPrincipal principal) {
        Authentication auth = new UsernamePasswordAuthenticationToken(
                principal,
                null,
                principal.getAuthorities()
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private boolean isValidSecret(String providedSecret) {
        if (providedSecret == null || providedSecret.isEmpty()) {
            return false;
        }
        return MessageDigest.isEqual(
                expectedSecretBytes,
                providedSecret.getBytes(StandardCharsets.UTF_8)
        );
    }
}
