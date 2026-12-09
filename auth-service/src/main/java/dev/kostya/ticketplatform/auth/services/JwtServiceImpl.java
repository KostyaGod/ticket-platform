package dev.kostya.ticketplatform.auth.services;

import dev.kostya.ticketplatform.auth.security.TokenIdentity;
import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.auth.config.JwtProperties;
import dev.kostya.ticketplatform.auth.exception.InvalidCredentialsException;
import dev.kostya.ticketplatform.auth.security.Tokens;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

/**
 * Реализация сервиса для работы с JSON Web Token (JWT).
 * <p>
 * Обеспечивает раздельное управление токенами доступа (Access Token) и обновления (Refresh Token):
 * <ul>
 *   <li><b>Access Token:</b> Короткоживущий токен, подписываемый отдельным секретом ({@code accessSecret}),
 *       содержит идентификатор пользователя (subject), роль (claim "role") и ID сессии (claim "session").
 *       Используется для авторизации запросов без обращения к БД.</li>
 *   <li><b>Refresh Token:</b> Долгоживущий токен, подписываемый отдельным секретом ({@code refreshSecret}),
 *       содержит ID пользователя, ID сессии и уникальный идентификатор токена (claim "jti").
 *       Используется для безопасной ротации сессии.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class JwtServiceImpl implements JwtService {
    private final JwtProperties properties;
    private SecretKey accessKey;
    private SecretKey refreshKey;

    @PostConstruct
    public void init() {
        getAccessKey();
        getRefreshKey();
    }

    /**
     * Генерирует пару токенов (Access и Refresh) для аутентифицированного пользователя.
     *
     * @param principal данные аутентифицированного пользователя
     * @param sessionId идентификатор связанной сессии в Redis
     * @param jti       уникальный идентификатор Refresh токена
     * @return пара сгенерированных токенов {@link Tokens}
     */
    @Override
    public Tokens generateTokenPair(
            UserPrincipal principal,
            UUID sessionId,
            UUID jti
    ) {
        return new Tokens(
                generateAccessToken(principal, sessionId),
                generateRefreshToken(principal, sessionId, jti)
        );
    }

    /**
     * Создает подписанный Access JWT токен.
     *
     * @param userPrincipal данные пользователя
     * @param sessionId     идентификатор сессии
     * @return строка компактного JWT токена
     */
    @Override
    public String generateAccessToken(
            UserPrincipal userPrincipal,
            UUID sessionId
    ) {
        return Jwts.builder()
                .subject(String.valueOf(userPrincipal.getId()))
                .claim("role", userPrincipal.getRole().name())
                .claim("session", sessionId.toString())
                .issuedAt(new Date())
                .expiration(new Date(
                        System.currentTimeMillis() + properties.getAccessExpiration()
                ))
                .signWith(accessKey)
                .compact();
    }

    /**
     * Создает подписанный Refresh JWT токен с включением случайного JTI.
     *
     * @param userPrincipal данные пользователя
     * @param sessionId     идентификатор сессии
     * @param jti           уникальный идентификатор токена для защиты от Replay атак
     * @return строка компактного JWT токена
     */
    @Override
    public String generateRefreshToken(
            UserPrincipal userPrincipal,
            UUID sessionId,
            UUID jti
    ) {
        return Jwts.builder()
                .subject(String.valueOf(userPrincipal.getId()))
                .claim("jti", jti.toString())
                .claim("session", sessionId.toString())
                .issuedAt(new Date())
                .expiration(new Date(
                        System.currentTimeMillis() + properties.getRefreshExpiration()
                ))
                .signWith(refreshKey)
                .compact();
    }

    /**
     * Проверяет валидность и подпись переданного Access токена.
     *
     * @param token строка токена
     * @return {@code true}, если подпись корректна и срок действия не истек
     */
    @Override
    public boolean validateAccess(String token) {
        return extractTokenIdentity(token).isPresent();
    }

    /**
     * Проверяет валидность и подпись переданного Refresh токена.
     *
     * @param token строка токена
     * @return {@code true}, если токен валиден
     */
    @Override
    public boolean validateRefresh(String token) {
        try {
            Claims claims = extractClaimsRefresh(token);
            String subject = claims.getSubject();
            String sessionClaim = claims.get("session", String.class);
            String jtiClaim = claims.get("jti", String.class);
            if (subject == null || sessionClaim == null || jtiClaim == null) {
                return false;
            }
            Long.valueOf(subject);
            UUID.fromString(sessionClaim);
            UUID.fromString(jtiClaim);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    @Override
    public Long extractUserIdAccess(String token) {
        return parseUserId(extractClaimsAccess(token).getSubject());
    }

    @Override
    public Long extractUserIdRefresh(String token) {
        return parseUserId(extractClaimsRefresh(token).getSubject());
    }

    @Override
    public UUID extractSessionIdAccess(String token) {
        return parseUuid(extractClaimsAccess(token).get("session", String.class));
    }

    @Override
    public UUID extractSessionIdRefresh(String token) {
        return parseUuid(extractClaimsRefresh(token).get("session", String.class));
    }

    @Override
    public Role extractRole(String token) {
        String roleClaim = extractClaimsAccess(token).get("role", String.class);
        if (roleClaim == null) {
            throw new InvalidCredentialsException();
        }
        try {
            return Role.valueOf(roleClaim);
        } catch (IllegalArgumentException ex) {
            throw new InvalidCredentialsException();
        }
    }

    @Override
    public UUID extractJTI(String token) {
        return parseUuid(extractClaimsRefresh(token).get("jti", String.class));
    }

    @Override
    public Optional<TokenIdentity> extractTokenIdentity(String token) {
        try {
            Claims claims = extractClaimsAccess(token);
            String subject = claims.getSubject();
            String roleClaim = claims.get("role", String.class);
            String sessionClaim = claims.get("session", String.class);
            if (subject == null || roleClaim == null || sessionClaim == null) {
                return Optional.empty();
            }
            Long userId = Long.valueOf(subject);
            Role role = Role.valueOf(roleClaim);
            UUID sessionId = UUID.fromString(sessionClaim);

            return Optional.of(new TokenIdentity(userId, role, sessionId));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private Long parseUserId(String subject) {
        if (subject == null) {
            throw new InvalidCredentialsException();
        }
        try {
            return Long.valueOf(subject);
        } catch (NumberFormatException ex) {
            throw new InvalidCredentialsException();
        }
    }

    private UUID parseUuid(String value) {
        if (value == null) {
            throw new InvalidCredentialsException();
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            throw new InvalidCredentialsException();
        }
    }

    private Claims extractClaimsAccess(String token) {
        return Jwts.parser()
                .verifyWith(accessKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private Claims extractClaimsRefresh(String token) {
        return Jwts.parser()
                .verifyWith(refreshKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private void getAccessKey() {
        byte[] keyBytes = Decoders.BASE64.decode(properties.getAccessSecret());
        accessKey = Keys.hmacShaKeyFor(keyBytes);
    }

    private void getRefreshKey() {
        byte[] keyBytes = Decoders.BASE64.decode(properties.getRefreshSecret());
        refreshKey = Keys.hmacShaKeyFor(keyBytes);
    }
}
