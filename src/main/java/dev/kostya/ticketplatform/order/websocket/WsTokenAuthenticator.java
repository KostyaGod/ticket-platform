package dev.kostya.ticketplatform.order.websocket;

import org.springframework.security.core.Authentication;

import java.util.Optional;

public interface WsTokenAuthenticator {
    Optional<Authentication> authenticate(String token);
}
