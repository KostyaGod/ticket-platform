package dev.kostya.ticketplatform.waitingroom.services;

import dev.kostya.ticketplatform.waitingroom.config.WaitingRoomProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

@Service
public class JjwtQueueTokenService implements QueueTokenService {
    private static final String CLAIM_SESSION_ID = "sid";

    private final SecretKey secretKey;

    public JjwtQueueTokenService(WaitingRoomProperties properties) {
        this.secretKey = Keys.hmacShaKeyFor(
                properties.getTokenSecret().getBytes( StandardCharsets.UTF_8 )
        );
    }

    @Override
    public String generateToken(Long userId, Long sessionId, Instant expiresAt) {
        return Jwts.builder()
                .subject( String.valueOf( userId ) )
                .claim( CLAIM_SESSION_ID, sessionId )
                .issuedAt( new Date() )
                .expiration( Date.from( expiresAt ) )
                .signWith( secretKey )
                .compact();
    }

    @Override
    public boolean isValidToken(String token, Long expectedUserId, Long expectedSessionId) {
        if (token == null || token.isBlank()
                || expectedUserId == null || expectedSessionId == null) {
            return false;
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith( secretKey )
                    .build()
                    .parseSignedClaims( token )
                    .getPayload();

            String subject = claims.getSubject();
            Number sessionIdClaim = claims.get( CLAIM_SESSION_ID, Number.class );

            return String.valueOf( expectedUserId ).equals( subject )
                    && sessionIdClaim != null
                    && expectedSessionId.equals( sessionIdClaim.longValue() );
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }
}
