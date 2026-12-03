package dev.kostya.ticketplatform.waitingroom.services;

import java.time.Instant;

public interface QueueTokenService {
    String generateToken(Long userId, Long sessionId, Instant expiresAt);
    boolean isValidToken(String token, Long expectedUserId, Long expectedSessionId);
}
