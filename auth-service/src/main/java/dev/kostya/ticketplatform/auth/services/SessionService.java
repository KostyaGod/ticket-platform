package dev.kostya.ticketplatform.auth.services;

import dev.kostya.ticketplatform.auth.dto.response.SessionResponse;
import dev.kostya.ticketplatform.auth.security.Session;
import dev.kostya.ticketplatform.common.security.UserPrincipal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SessionService {
    Session createSession(UserPrincipal userPrincipal);
    void deleteSession(UUID sessionId, Long userId);
    void deleteAllSessions(Long userId);
    Optional<UUID> rotateJTI(UUID sessionId, UUID expectedJti);
    boolean validate(UUID sessionId, UUID jti);
    void save(Session session);

    List<SessionResponse> getSessions(Long userId, UUID currentSessionId);
}
