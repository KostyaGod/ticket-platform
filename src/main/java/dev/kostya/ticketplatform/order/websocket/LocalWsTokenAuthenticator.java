package dev.kostya.ticketplatform.order.websocket;

import dev.kostya.ticketplatform.auth.security.AuthUserPrincipal;
import dev.kostya.ticketplatform.auth.security.TokenIdentity;
import dev.kostya.ticketplatform.auth.services.JwtService;
import dev.kostya.ticketplatform.auth.services.StaffAccessService;
import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.security.StaffAccessSnapshot;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class LocalWsTokenAuthenticator implements WsTokenAuthenticator {
    private final JwtService jwtService;
    private final StaffAccessService staffAccessService;

    @Override
    public Optional<Authentication> authenticate(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        return jwtService.extractTokenIdentity(token)
                .map(this::resolvePrincipal)
                .map(principal -> new UsernamePasswordAuthenticationToken(
                        principal,
                        null,
                        principal.getAuthorities()
                ));
    }

    private AuthUserPrincipal resolvePrincipal(TokenIdentity identity) {
        if (identity.role() == Role.ROLE_CLIENT) {
            return new AuthUserPrincipal(
                    identity.userId(),
                    identity.role(),
                    identity.sessionId(),
                    List.of()
            );
        }

        try {
            StaffAccessSnapshot access = staffAccessService.resolve(identity.userId());
            if (!access.active() || access.role() != identity.role()) {
                return null;
            }
            return new AuthUserPrincipal(
                    access.userId(),
                    access.role(),
                    identity.sessionId(),
                    access.scopes()
            );
        } catch (Exception ex) {
            log.error("Failed to resolve staff access for WebSocket user {}: {}",
                    identity.userId(), ex.getMessage(), ex);
            return null;
        }
    }
}
