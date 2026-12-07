package dev.kostya.ticketplatform.order.websocket;

import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.order.repositories.SessionSnapshotRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Component
@RequiredArgsConstructor
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final String AUTHORIZATION_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String QUEUE_TOKEN_HEADER = "X-Queue-Token";
    private static final Pattern SEAT_MAP_TOPIC_PATTERN = Pattern.compile("^/topic/sessions/(\\d+)/seats$");

    private final WsTokenAuthenticator tokenAuthenticator;
    private final WsQueueTokenVerifier queueTokenVerifier;
    private final SessionSnapshotRepository sessionSnapshotRepository;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }
        if (accessor.getCommand() == StompCommand.CONNECT) {
            handleConnect(accessor);
        } else if (accessor.getCommand() == StompCommand.SUBSCRIBE) {
            handleSubscribe(accessor);
        }
        return message;
    }

    private void handleConnect(StompHeaderAccessor accessor) {
        String authHeader = accessor.getFirstNativeHeader(AUTHORIZATION_HEADER);
        if (authHeader != null && authHeader.startsWith(BEARER_PREFIX)) {
            String token = authHeader.substring(BEARER_PREFIX.length()).trim();
            Authentication authentication = tokenAuthenticator.authenticate(token)
                    .orElseThrow(() -> new AccessDeniedException("Invalid or expired JWT token"));
            accessor.setUser(authentication);
            return;
        }
        if (extractUserPrincipal(accessor.getUser()) == null) {
            throw new AccessDeniedException("Authentication required for WebSocket connection");
        }
    }

    private void handleSubscribe(StompHeaderAccessor accessor) {
        UserPrincipal principal = extractUserPrincipal(accessor.getUser());
        if (principal == null) {
            throw new AccessDeniedException("Authentication required to subscribe");
        }

        String destination = accessor.getDestination();
        if (destination == null) {
            throw new AccessDeniedException("Subscription destination is required");
        }

        Matcher matcher = SEAT_MAP_TOPIC_PATTERN.matcher(destination);
        if (!matcher.matches()) {
            throw new AccessDeniedException("Unsupported subscription destination: " + destination);
        }

        Long sessionId = Long.valueOf(matcher.group(1));
        if (!queueTokenVerifier.isWaitingRoomEnabled()) {
            return;
        }
        if (hasStaffSeatMapAccess(principal, sessionId)) {
            return;
        }

        String queueToken = accessor.getFirstNativeHeader(QUEUE_TOKEN_HEADER);
        if (!queueTokenVerifier.isValidToken(queueToken, principal.getId(), sessionId)) {
            throw new AccessDeniedException("Valid X-Queue-Token header is required for session " + sessionId);
        }
    }

    private boolean hasStaffSeatMapAccess(UserPrincipal principal, Long sessionId) {
        if (principal.hasGlobalAccess()) {
            return true;
        }

        return sessionSnapshotRepository.findById(sessionId)
                .map(snapshot -> principal.canPerformOnVenue(
                        snapshot.getOrganizationId(),
                        snapshot.getVenueId(),
                        Permission.TICKET_READ
                ))
                .orElse(false);
    }

    private UserPrincipal extractUserPrincipal(Principal user) {
        if (user instanceof Authentication auth && auth.getPrincipal() instanceof UserPrincipal principal) {
            return principal;
        }
        return null;
    }
}
