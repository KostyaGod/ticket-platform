package dev.kostya.ticketplatform.order.websocket;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

@Component
public class StatelessWsQueueTokenVerifier implements WsQueueTokenVerifier {
    private static final String CLAIM_SESSION_ID = "sid";

    private final boolean waitingRoomEnabled;
    private final SecretKey secretKey;

    public StatelessWsQueueTokenVerifier(
            @Value("${booking.waiting-room.enabled:false}") boolean waitingRoomEnabled,
            @Value("${booking.waiting-room.token-secret:waiting-room-dev-secret-key-change-in-production-32bytes}")
            String tokenSecret
    ) {
        this.waitingRoomEnabled = waitingRoomEnabled;
        this.secretKey = Keys.hmacShaKeyFor(tokenSecret.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public boolean isWaitingRoomEnabled() {
        return waitingRoomEnabled;
    }

    @Override
    public boolean isValidToken(String token, Long userId, Long sessionId) {
        if (token == null || token.isBlank() || userId == null || sessionId == null) {
            return false;
        }

        try {
            Claims claims = Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            String subject = claims.getSubject();
            Number sidClaim = claims.get(CLAIM_SESSION_ID, Number.class);
            return String.valueOf(userId).equals(subject)
                    && sidClaim != null
                    && sessionId.equals(sidClaim.longValue());
        } catch (JwtException | IllegalArgumentException ex) {
            return false;
        }
    }
}
