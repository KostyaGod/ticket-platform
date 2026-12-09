package dev.kostya.ticketplatform.auth.repositories;

import dev.kostya.ticketplatform.auth.dto.response.SessionResponse;
import dev.kostya.ticketplatform.auth.security.Session;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface SessionRepository {
    void save(Session session);
    Optional<Session> findById(UUID sessionId);
    boolean rotateJti(UUID sessionId, UUID expectedJti, UUID newJti, long newExpiresAt, long ttlMs);
    void delete(UUID sessionId, Long userId);
    void deleteAllByUserId(Long userId);
    boolean existsBySessionIdAndUserId(UUID sessionId, Long userId);
    Set<UUID> findSessionIdsByUserId(Long userId);
    List<SessionResponse> findAllByUserId(Long userId, UUID currentSessionId);
}
